package com.snkb.chieftimer.online

object OnlineSync {
    fun interface OnlineStep {
        suspend fun run(api: CocApi, tag: String, player: PlayerSummary, cache: OnlineCache, now: Long): StepResult
    }

    data class StepResult(val cache: OnlineCache, val error: ApiError? = null, val note: String? = null)

    data class Result(val cache: OnlineCache, val player: PlayerSummary?, val error: ApiError?, val notes: List<String> = emptyList())

    suspend fun refresh(api: CocApi, tag: String, previous: OnlineCache, now: Long, steps: List<OnlineStep>): Result {
        val attempted = previous.copy(lastAttemptAt = now)
        val player = when (val r = api.get(CocPaths.player(tag))) {
            is ApiResponse.Error -> return Result(attempted.copy(error = r.reason.short), previous.player, r.reason)
            is ApiResponse.Ok -> r
        }
        val summary = runCatching { ApiJson.decodeFromString(PlayerSummary.serializer(), player.json) }.getOrNull()
            ?: return Result(attempted.copy(error = ApiError.BAD_DATA.short), previous.player, ApiError.BAD_DATA)
        var cache = attempted.with(OnlineCache.PLAYER, player.json, now)
        var reported: ApiError? = null
        val notes = mutableListOf<String>()
        for (step in steps) {
            val name = step.javaClass.simpleName.removeSuffix("Step").lowercase()
            val r = try {
                step.run(api, tag, summary, cache, now)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                StepResult(cache, ApiError.BAD_DATA, "failed: ${t.javaClass.simpleName}: ${t.message?.take(120)}")
            }
            cache = r.cache
            if (reported == null && r.error != null && r.error != ApiError.PRIVATE) reported = r.error
            notes += "$name " + (r.note ?: r.error?.short ?: "ok")
        }
        return Result(cache.copy(lastSuccessAt = now, error = reported?.short), summary, reported, notes)
    }
}
