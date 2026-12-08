package gg.veyra.client.network.p2p

import gg.veyra.client.network.eos.EosProductUserId
import java.net.SocketAddress

internal data class EosVoicechatAddress(val remote: EosProductUserId) : SocketAddress()
