package gg.veyra.client.social

import org.apache.logging.log4j.LogManager
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.lang.management.ManagementFactory
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets

/**
 * Shows "Playing Veyra" in Discord from the game process itself, so it stays up after the
 * launcher has closed (the "close launcher on launch" setting). The launcher passes the
 * Discord application id and the Minecraft version as system properties, and leaves them out
 * when the player turned Discord rich presence off, so this does nothing then.
 *
 * Plain Discord IPC (no library): works on every Minecraft version, Java 8 included on Windows.
 * Unix sockets need Java 16+.
 */
object DiscordPresence {
    private val LOGGER = LogManager.getLogger("Veyra/DiscordPresence")

    private const val ID_PROPERTY = "veyra.discord.clientId"
    private const val VERSION_PROPERTY = "veyra.discord.version"
    private const val LARGE_IMAGE = "onelauncher_logo_512"
    private const val RETRY_MILLIS = 30_000L

    @Volatile
    private var started = false

    fun start() {
        val clientId = System.getProperty(ID_PROPERTY)?.trim().orEmpty()
        if (clientId.isEmpty() || !clientId.all(Char::isDigit) || started) return
        started = true

        val version = System.getProperty(VERSION_PROPERTY)?.trim().orEmpty()
        val startedAt = System.currentTimeMillis() / 1000
        Thread({ run(clientId, version, startedAt) }, "Veyra-DiscordPresence").apply {
            isDaemon = true
            start()
        }
    }

    private fun run(clientId: String, version: String, startedAt: Long) {
        while (true) {
            try {
                connect()?.use { connection ->
                    handshake(connection, clientId)
                    setActivity(connection, version, startedAt)
                    // Discord answers every frame; keep reading so the pipe never fills up and
                    // so a closed Discord is noticed and reconnected to.
                    while (true) readFrame(connection.input)
                }
            } catch (error: Exception) {
                LOGGER.debug("Discord presence connection ended: {}", error.toString())
            }
            try {
                Thread.sleep(RETRY_MILLIS)
            } catch (_: InterruptedException) {
                return
            }
        }
    }

    private class Connection(val input: InputStream, val output: OutputStream, private val close: () -> Unit) :
        AutoCloseable {
        override fun close() = runCatching(close).let { }
    }

    private fun connect(): Connection? {
        val windows = System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)
        for (index in 0..9) {
            val connection = runCatching {
                if (windows) openPipe(index) else openSocket(index)
            }.getOrNull()
            if (connection != null) return connection
        }
        return null
    }

    private fun openPipe(index: Int): Connection {
        val pipe = RandomAccessFile("\\\\?\\pipe\\discord-ipc-$index", "rw")
        val input = object : InputStream() {
            override fun read(): Int = pipe.read()
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int = pipe.read(buffer, offset, length)
        }
        val output = object : OutputStream() {
            override fun write(byte: Int) = pipe.write(byte)
            override fun write(buffer: ByteArray, offset: Int, length: Int) = pipe.write(buffer, offset, length)
        }
        return Connection(input, output) { pipe.close() }
    }

    private fun openSocket(index: Int): Connection {
        val directories = listOfNotNull(
            System.getenv("XDG_RUNTIME_DIR"),
            System.getenv("TMPDIR"),
            System.getenv("TMP"),
            System.getenv("TEMP"),
            "/tmp",
        )
        // UnixDomainSocketAddress arrives in Java 16, so reach it by reflection to keep Java 8 compiling.
        val addressClass = Class.forName("java.net.UnixDomainSocketAddress")
        val protocolFamily = Class.forName("java.net.StandardProtocolFamily").getField("UNIX").get(null)
        val open = SocketChannel::class.java.getMethod("open", Class.forName("java.net.ProtocolFamily"))
        for (directory in directories) {
            val candidates = listOf(
                java.nio.file.Paths.get(directory, "discord-ipc-$index"),
                java.nio.file.Paths.get(directory, "snap.discord", "discord-ipc-$index"),
                java.nio.file.Paths.get(directory, "app", "com.discordapp.Discord", "discord-ipc-$index"),
            )
            for (path in candidates) {
                val channel = runCatching {
                    val address = addressClass.getMethod("of", java.nio.file.Path::class.java).invoke(null, path)
                    val channel = open.invoke(null, protocolFamily) as SocketChannel
                    channel.connect(address as java.net.SocketAddress)
                    channel
                }.getOrNull() ?: continue
                return Connection(Channels.newInputStream(channel), Channels.newOutputStream(channel)) {
                    channel.close()
                }
            }
        }
        error("no Discord socket")
    }

    private fun handshake(connection: Connection, clientId: String) {
        writeFrame(connection.output, 0, """{"v":1,"client_id":"$clientId"}""")
        readFrame(connection.input)
    }

    private fun setActivity(connection: Connection, version: String, startedAt: Long) {
        val pid = ManagementFactory.getRuntimeMXBean().name.substringBefore('@').toLongOrNull() ?: 0L
        val state = if (version.isEmpty()) "" else ""","state":"${escape("Minecraft $version")}""""
        val activity = """{"details":"Playing Veyra"$state,""" +
            """"timestamps":{"start":$startedAt},""" +
            """"assets":{"large_image":"$LARGE_IMAGE","large_text":"Veyra Client"}}"""
        val payload = """{"cmd":"SET_ACTIVITY","args":{"pid":$pid,"activity":$activity},"nonce":"veyra-${System.nanoTime()}"}"""
        writeFrame(connection.output, 1, payload)
    }

    private fun escape(text: String): String =
        text.replace("\\", "\\\\").replace("\"", "\\\"").filter { it >= ' ' }

    private fun writeFrame(output: OutputStream, opcode: Int, json: String) {
        val body = json.toByteArray(StandardCharsets.UTF_8)
        val frame = ByteBuffer.allocate(8 + body.size).order(ByteOrder.LITTLE_ENDIAN)
        frame.putInt(opcode).putInt(body.size).put(body)
        output.write(frame.array())
        output.flush()
    }

    private fun readFrame(input: InputStream) {
        val header = readFully(input, 8)
        val length = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getInt(4)
        require(length in 0..1_000_000) { "bad frame length $length" }
        readFully(input, length)
    }

    private fun readFully(input: InputStream, length: Int): ByteArray {
        val data = ByteArray(length)
        var read = 0
        while (read < length) {
            val count = input.read(data, read, length - read)
            if (count < 0) throw java.io.EOFException()
            read += count
        }
        return data
    }
}
