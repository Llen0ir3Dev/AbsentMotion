package app.absentmotion.aiagent.core

import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

interface AiRequestHandle : Closeable {
    fun cancel()
    override fun close() = cancel()
    val isCancelled: Boolean
}

class AiCancellationToken : AiRequestHandle {
    private val cancelled = AtomicBoolean(false)
    @Volatile private var onCancel: (() -> Unit)? = null

    override fun cancel() {
        if (cancelled.compareAndSet(false, true)) onCancel?.invoke()
    }

    override val isCancelled: Boolean get() = cancelled.get()

    fun throwIfCancelled() {
        if (isCancelled) throw AiCancelledException()
    }

    fun onCancel(block: () -> Unit) {
        onCancel = block
        if (isCancelled) block()
    }
}

interface AiProvider {
    val name: String
    fun complete(config: AiProviderConfig, request: AiChatRequest, cancel: AiCancellationToken = AiCancellationToken()): AiResponse

    fun stream(
        config: AiProviderConfig,
        request: AiChatRequest,
        cancel: AiCancellationToken = AiCancellationToken(),
        onDelta: (String) -> Unit,
    ): AiResponse = complete(config, request, cancel).also { if (it.text.isNotEmpty()) onDelta(it.text) }
}
