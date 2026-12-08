package gg.veyra.client.cosmetics.signals

interface PlayerSignalsRenderAccess {
    fun `veyra$signals`(): PlayerSignalRecord?

    fun `veyra$setSignals`(record: PlayerSignalRecord?)
}
