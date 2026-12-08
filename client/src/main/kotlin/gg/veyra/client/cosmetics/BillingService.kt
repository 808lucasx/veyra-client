package gg.veyra.client.cosmetics

import gg.veyra.libs.ktor.client.plugins.ClientRequestException
import gg.veyra.libs.ktor.client.request.setBody
import gg.veyra.libs.ktor.http.ContentType
import gg.veyra.libs.ktor.http.HttpStatusCode
import gg.veyra.libs.ktor.http.contentType
import org.apache.logging.log4j.LogManager
import gg.veyra.client.VeyraClient
import gg.veyra.client.VeyraConfig
import gg.veyra.client.network.http.getBodyAuthorized
import gg.veyra.client.network.http.postBodyAuthorized
import gg.veyra.client.network.http.responses.CreateCheckoutRequest
import gg.veyra.client.network.http.responses.CreateCheckoutResponse
import gg.veyra.client.network.http.responses.TransactionInfo
import gg.veyra.client.network.http.responses.TransactionsResponse
import gg.veyra.client.utils.ClientPlatform

object BillingService {
    private val LOGGER = LogManager.getLogger()

    class AlreadyOwnedException(message: String) : Exception(message)

    enum class CheckoutOutcome { Opened, Completed }

    suspend fun createCheckout(productIds: List<String>): Result<CreateCheckoutResponse> {
        val products = productIds.filter { it.isNotBlank() }
        if (products.isEmpty()) {
            return Result.failure(IllegalArgumentException("Nothing to check out"))
        }
        val player = ClientPlatform.localPlayerUuid().toString()
        val result = VeyraClient.HTTP.postBodyAuthorized<CreateCheckoutResponse>(
            "${VeyraConfig.apiUrl}/v1/checkout/create",
        ) {
            contentType(ContentType.Application.Json)
            setBody(CreateCheckoutRequest(player = player, products = products))
        }

        val error = result.exceptionOrNull() ?: return result
        alreadyOwned(error)?.let { message ->
            LOGGER.info("Checkout refused by the backend: {}", message)
            return Result.failure(AlreadyOwnedException(message))
        }
        LOGGER.error("Failed to create checkout", error)
        return result
    }

    private fun alreadyOwned(error: Throwable): String? {
        val conflict = error as? ClientRequestException ?: return null
        if (conflict.response.status != HttpStatusCode.Conflict) return null
        return conflict.message.substringAfter("Text: \"", "").substringBeforeLast('"')
            .takeIf { it.isNotBlank() }
            ?: "You already own this item."
    }

    suspend fun checkoutAndOpen(productIds: List<String>): Result<CheckoutOutcome> =
        createCheckout(productIds).map { response ->
            if (response.completed) {
                VeyraClient.refreshCosmetics()
                CheckoutOutcome.Completed
            } else {
                ClientPlatform.openUri(response.url)
                CheckoutOutcome.Opened
            }
        }

    suspend fun fetchTransactions(): Result<List<TransactionInfo>> =
        VeyraClient.HTTP
            .getBodyAuthorized<TransactionsResponse>("${VeyraConfig.apiUrl}/transactions/player")
            .map { it.transactions.sortedByDescending { tx -> tx.id } }
            .onFailure { LOGGER.error("Failed to fetch transactions", it) }
}
