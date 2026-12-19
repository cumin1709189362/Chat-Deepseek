package com.teosinte.chatdeepseek.ui.markdown

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.text.Layout
import android.text.Spanned
import android.text.style.AlignmentSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.util.LruCache
import android.util.TypedValue
import android.widget.TextView
import androidx.annotation.ColorInt
import io.noties.markwon.AbstractMarkwonPlugin
import io.noties.markwon.MarkwonVisitor
import io.noties.markwon.core.MarkwonTheme
import io.noties.markwon.image.AsyncDrawable
import io.noties.markwon.image.AsyncDrawableLoader
import io.noties.markwon.image.AsyncDrawableScheduler
import io.noties.markwon.image.AsyncDrawableSpan
import io.noties.markwon.image.ImageSizeResolver
import ru.noties.jlatexmath.JLatexMathDrawable
import java.io.Closeable
import java.util.concurrent.ExecutorService
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Markwon 的 LaTeX 扩展只识别 `$$...$$`，且每个快照都会创建新的 AsyncDrawable，公式会异步重算。
 * 这里直接复用其底层 JLaTeXMath 0.2.0，并自行补齐：
 * - `$...$`、`\\(...\\)`、`$$...$$`、`\\[...\\]` 以及独立公式块；
 * - 以“公式源码”为键的结果缓存，流式重绘时已完成公式立即复用，不闪烁；
 * - 未闭合公式显示状态占位而不是裸露源码；失败时显示安全降级文案。
 *
 * 公式样式与颜色按渲染器实例固定；Activity 重建（包括切换深色模式）会创建新实例与新缓存。
 */
internal class MarkdownMathPlugin(
    context: Context,
    private val inlineTextSizePx: Float,
    private val blockTextSizePx: Float,
    @ColorInt private val textColor: Int,
    @ColorInt private val formulaBlockBackgroundColor: Int,
    @ColorInt private val placeholderBackgroundColor: Int,
    @ColorInt private val placeholderTextColor: Int,
    @ColorInt private val errorTextColor: Int,
) : AbstractMarkwonPlugin(), Closeable {

    @Volatile
    var isStreaming: Boolean = false

    private val displayMetrics = context.resources.displayMetrics
    private val density = displayMetrics.density
    private val executor: ExecutorService = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "chatdeepseek-latex").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    private val labelTextSize = sp(13f)
    private val labelPadH = dp(8)
    private val labelPadV = dp(4)
    private val labelRadius = dp(6).toFloat()
    private val pendingText = context.getString(com.teosinte.chatdeepseek.R.string.markdown_formula_pending)
    private val unclosedText = context.getString(com.teosinte.chatdeepseek.R.string.markdown_formula_unclosed)
    private val errorText = context.getString(com.teosinte.chatdeepseek.R.string.markdown_formula_error)

    private val inlineLoader = MathRenderLoader(
        executor = executor,
        mainHandler = mainHandler,
        isBlock = false,
        textSizePx = inlineTextSizePx,
        formulaColor = textColor,
        blockBackgroundColor = 0,
        cornerRadius = 0f,
        padding = RenderPadding(0, 0, 0, 0),
        pendingLabel = LabelSpec(pendingText, labelTextSize, placeholderTextColor, placeholderBackgroundColor, labelPadH, labelPadV, labelRadius),
        errorLabel = LabelSpec(errorText, labelTextSize, errorTextColor, placeholderBackgroundColor, labelPadH, labelPadV, labelRadius),
    )
    private val blockLoader = MathRenderLoader(
        executor = executor,
        mainHandler = mainHandler,
        isBlock = true,
        textSizePx = blockTextSizePx,
        formulaColor = textColor,
        blockBackgroundColor = formulaBlockBackgroundColor,
        cornerRadius = dp(10).toFloat(),
        padding = RenderPadding(dp(10), dp(8), dp(10), dp(8)),
        pendingLabel = LabelSpec(pendingText, labelTextSize, placeholderTextColor, placeholderBackgroundColor, labelPadH, labelPadV, labelRadius),
        errorLabel = LabelSpec(errorText, labelTextSize, errorTextColor, placeholderBackgroundColor, labelPadH, labelPadV, labelRadius),
    )

    override fun configureParser(builder: org.commonmark.parser.Parser.Builder) {
        builder.customBlockParserFactory(MathBlockParserFactory { isStreaming })
    }

    override fun configureVisitor(builder: MarkwonVisitor.Builder) {
        builder.on(MathNode::class.java, object : MarkwonVisitor.NodeVisitor<MathNode> {
            override fun visit(visitor: MarkwonVisitor, node: MathNode) {
                appendMath(visitor, node.latex, node.state, displayStyle = node.display, blockOrigin = false)
            }
        })
        builder.on(MathBlockNode::class.java, object : MarkwonVisitor.NodeVisitor<MathBlockNode> {
            override fun visit(visitor: MarkwonVisitor, node: MathBlockNode) {
                visitor.blockStart(node)
                appendMath(visitor, node.latex, node.state, displayStyle = true, blockOrigin = true)
                visitor.blockEnd(node)
            }
        })
    }

    private fun appendMath(
        visitor: MarkwonVisitor,
        latex: String,
        state: MathState,
        displayStyle: Boolean,
        blockOrigin: Boolean,
    ) {
        val trimmed = latex.trim()
        if (trimmed.isEmpty()) return

        val start = visitor.length()
        val loader = if (displayStyle) blockLoader else inlineLoader

        if (state != MathState.COMPLETE) {
            val pending = state == MathState.PENDING
            val label = if (pending) pendingText else unclosedText
            visitor.builder().append(label)
            val end = visitor.length()
            // 直接写入可读文案而不是源码，TextView 的复制/无障碍也能读到状态。
            visitor.builder().setSpan(
                BackgroundColorSpan(placeholderBackgroundColor),
                start,
                end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            visitor.builder().setSpan(
                ForegroundColorSpan(if (pending) placeholderTextColor else errorTextColor),
                start,
                end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
            if (blockOrigin) {
                visitor.builder().setSpan(
                    AlignmentSpan.Standard(Layout.Alignment.ALIGN_CENTER),
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
                )
            }
            return
        }

        visitor.builder().append('\uFFFC')
        val drawable = MathAsyncDrawable(
            destination = trimmed,
            loader = loader,
            imageSizeResolver = if (displayStyle) BlockMathSizeResolver() else InlineMathSizeResolver(),
            imageSize = null,
        )
        // 命中缓存时在 setText 前就放入结果，不出现额外占位帧。
        loader.cachedWrapperOrNull(trimmed)?.let(drawable::setResult)

        val theme: MarkwonTheme = visitor.configuration().theme()
        val span = if (displayStyle) {
            AsyncDrawableSpan(theme, drawable, AsyncDrawableSpan.ALIGN_CENTER, false)
        } else {
            InlineMathSpan(theme, drawable)
        }
        visitor.builder().setSpan(span, start, visitor.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    override fun beforeSetText(textView: TextView, markdown: Spanned) {
        AsyncDrawableScheduler.unschedule(textView)
    }

    override fun afterSetText(textView: TextView) {
        AsyncDrawableScheduler.schedule(textView)
    }

    override fun close() {
        isStreaming = false
        mainHandler.removeCallbacksAndMessages(null)
        inlineLoader.close()
        blockLoader.close()
        executor.shutdownNow()
    }

    private fun dp(value: Int): Int = (value * density + 0.5f).toInt()

    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, displayMetrics)
}

private class MathAsyncDrawable(
    destination: String,
    loader: AsyncDrawableLoader,
    imageSizeResolver: ImageSizeResolver,
    imageSize: io.noties.markwon.image.ImageSize?,
) : AsyncDrawable(destination, loader, imageSizeResolver, imageSize)

/**
 * 让行内公式像普通文字一样以上下各半行高参与基线；大公式缩小到可用宽度。
 * 具体缩放与缓存由 [MarkdownMathPlugin] 的 loader/resolver 完成。
 */
private class InlineMathSpan(
    theme: MarkwonTheme,
    drawable: AsyncDrawable,
) : AsyncDrawableSpan(theme, drawable, ALIGN_CENTER, false) {

    override fun getSize(
        paint: Paint,
        text: CharSequence,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?,
    ): Int {
        val result = drawable
        if (!result.hasResult()) return super.getSize(paint, text, start, end, fm)
        val rect = result.bounds
        if (fm != null) {
            val half = rect.bottom / 2
            fm.ascent = -half
            fm.descent = half
            fm.top = fm.ascent
            fm.bottom = 0
        }
        return rect.right
    }
}

private class InlineMathSizeResolver : ImageSizeResolver() {
    override fun resolveImageSize(drawable: AsyncDrawable): Rect {
        val result = drawable.result ?: return Rect(0, 0, 1, 1)
        val width = max(result.intrinsicWidth, 1)
        val height = max(result.intrinsicHeight, 1)
        val canvasWidth = drawable.lastKnownCanvasWidth
        if (canvasWidth > 0 && width > canvasWidth) {
            return Rect(0, 0, canvasWidth, max((1f * canvasWidth * height / width + 0.5f).toInt(), 1))
        }
        return Rect(0, 0, width, height)
    }
}

/** 块级公式占满可用宽度并居中；过宽时等比缩小。 */
private class BlockMathSizeResolver : ImageSizeResolver() {
    override fun resolveImageSize(drawable: AsyncDrawable): Rect {
        val result = drawable.result ?: return Rect(0, 0, 1, 1)
        val width = max(result.intrinsicWidth, 1)
        val height = max(result.intrinsicHeight, 1)
        val canvasWidth = drawable.lastKnownCanvasWidth
        if (canvasWidth <= 0) return Rect(0, 0, width, height)
        if (width < canvasWidth) return Rect(0, 0, canvasWidth, height)
        if (width > canvasWidth) {
            return Rect(0, 0, canvasWidth, max((1f * canvasWidth * height / width + 0.5f).toInt(), 1))
        }
        return Rect(0, 0, width, height)
    }
}

private data class RenderPadding(val left: Int, val top: Int, val right: Int, val bottom: Int)

private data class LabelSpec(
    val text: String,
    val textSize: Float,
    @ColorInt val textColor: Int,
    @ColorInt val backgroundColor: Int,
    val paddingH: Int,
    val paddingV: Int,
    val radius: Float,
)

/**
 * 所有异步公式结果都只在主线程更新。缓存命中在 [cachedWrapperOrNull] 中创建新的 Drawable 包装，
 * 避免同一个 Drawable 同时绑定到多个 TextView/AsyncDrawable 而争用回调与边界。
 */
private class MathRenderLoader(
    private val executor: ExecutorService,
    private val mainHandler: Handler,
    private val isBlock: Boolean,
    private val textSizePx: Float,
    @ColorInt private val formulaColor: Int,
    @ColorInt private val blockBackgroundColor: Int,
    private val cornerRadius: Float,
    private val padding: RenderPadding,
    private val pendingLabel: LabelSpec,
    private val errorLabel: LabelSpec,
) : AsyncDrawableLoader(), Closeable {

    private sealed interface Outcome {
        data class Success(val graphic: MathGraphic) : Outcome
        data class Failure(val text: String) : Outcome
    }

    private data class MathGraphic(val drawable: Drawable, val width: Int, val height: Int)

    private val cache = LruCache<String, Outcome>(128)
    private val waiting = HashMap<String, MutableList<MathAsyncDrawable>>()
    private val inFlight = HashSet<String>()
    @Volatile
    private var closed = false

    override fun load(drawable: AsyncDrawable) {
        if (closed) return
        val math = drawable as? MathAsyncDrawable ?: return
        val key = math.destination
        val hit = synchronized(cache) { cache.get(key) }
        if (hit != null) {
            // 必须延后一帧，让 AsyncDrawable 先挂上 TextView 的 callback。
            mainHandler.post { if (!closed && math.isAttached) math.setResult(wrapperFor(hit)) }
            return
        }

        synchronized(waiting) {
            waiting.getOrPut(key) { mutableListOf() }.add(math)
            if (key in inFlight) return
            inFlight.add(key)
        }
        executor.submit {
            val outcome = try {
                val normalized = LatexCompatibility.normalize(key)
                val formula = JLatexMathDrawable.builder(normalized)
                    .textSize(textSizePx)
                    .color(formulaColor)
                    .build()
                val width = formula.intrinsicWidth
                val height = formula.intrinsicHeight
                if (width <= 0 || height <= 0) {
                    Outcome.Failure("invalid formula size")
                } else {
                    Outcome.Success(MathGraphic(formula, width, height))
                }
            } catch (t: Throwable) {
                Outcome.Failure(t.message ?: t.javaClass.simpleName)
            }
            if (!closed) {
                mainHandler.post { finish(key, outcome) }
            }
        }
    }

    override fun cancel(drawable: AsyncDrawable) {
        val math = drawable as? MathAsyncDrawable ?: return
        synchronized(waiting) {
            waiting.values.forEach { it.remove(math) }
        }
    }

    override fun placeholder(drawable: AsyncDrawable): Drawable = createPendingLabel()

    fun cachedWrapperOrNull(source: String): Drawable? {
        val hit = synchronized(cache) { cache.get(source) } ?: return null
        return wrapperFor(hit)
    }

    fun createPendingLabel(): Drawable = labelDrawable(pendingLabel)

    private fun finish(key: String, outcome: Outcome) {
        if (closed) return
        synchronized(cache) { cache.put(key, outcome) }
        val targets = synchronized(waiting) {
            inFlight.remove(key)
            waiting.remove(key).orEmpty()
        }
        for (drawable in targets) {
            if (drawable.isAttached) {
                drawable.setResult(wrapperFor(outcome))
            }
        }
    }

    private fun wrapperFor(outcome: Outcome): Drawable = when (outcome) {
        is Outcome.Success -> MathResultDrawable(
            source = outcome.graphic.drawable,
            sourceWidth = outcome.graphic.width,
            sourceHeight = outcome.graphic.height,
            padding = padding,
            backgroundColor = if (isBlock) blockBackgroundColor else 0,
            cornerRadius = if (isBlock) cornerRadius else 0f,
        )

        is Outcome.Failure -> labelDrawable(errorLabel)
    }

    private fun labelDrawable(spec: LabelSpec): Drawable = MathLabelDrawable(spec)

    override fun close() {
        closed = true
        synchronized(waiting) {
            waiting.clear()
            inFlight.clear()
        }
        synchronized(cache) { cache.evictAll() }
    }
}

/**
 * 结果 Drawable 只包装一个不可变的 JLatexMathDrawable。源 Drawable 永远保持自身自然尺寸，
 * 包装器根据文本布局给出的 bounds 等比缩放、居中并绘制内边距与圆角背景。
 */
private class MathResultDrawable(
    private val source: Drawable,
    private val sourceWidth: Int,
    private val sourceHeight: Int,
    private val padding: RenderPadding,
    @ColorInt private val backgroundColor: Int,
    private val cornerRadius: Float,
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun getIntrinsicWidth(): Int = sourceWidth + padding.left + padding.right

    override fun getIntrinsicHeight(): Int = sourceHeight + padding.top + padding.bottom

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        if (bounds.isEmpty) return
        if (backgroundColor != 0) {
            paint.color = backgroundColor
            paint.style = Paint.Style.FILL
            rect.set(bounds)
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)
        }

        val availableWidth = max(bounds.width() - padding.left - padding.right, 1)
        val availableHeight = max(bounds.height() - padding.top - padding.bottom, 1)
        val scale = min(1f, min(availableWidth.toFloat() / sourceWidth, availableHeight.toFloat() / sourceHeight))
        val targetWidth = sourceWidth * scale
        val targetHeight = sourceHeight * scale
        val left = bounds.left + padding.left + (availableWidth - targetWidth) / 2f
        val top = bounds.top + padding.top + (availableHeight - targetHeight) / 2f

        val save = canvas.save()
        try {
            canvas.translate(left, top)
            if (scale != 1f) canvas.scale(scale, scale)
            source.draw(canvas)
        } finally {
            canvas.restoreToCount(save)
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}

private class MathLabelDrawable(
    private val spec: LabelSpec,
) : Drawable() {

    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = spec.textSize
        color = spec.textColor
        textAlign = Paint.Align.CENTER
    }
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = spec.backgroundColor
        style = Paint.Style.FILL
    }
    private val rect = RectF()
    private val intrinsicWidth = ceil(textPaint.measureText(spec.text)).toInt() + spec.paddingH * 2
    private val intrinsicHeight = ceil(
        textPaint.fontMetrics.descent - textPaint.fontMetrics.ascent,
    ).toInt() + spec.paddingV * 2

    override fun getIntrinsicWidth(): Int = intrinsicWidth

    override fun getIntrinsicHeight(): Int = intrinsicHeight

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        if (bounds.isEmpty) return
        if (spec.backgroundColor != 0) {
            rect.set(bounds)
            canvas.drawRoundRect(rect, spec.radius, spec.radius, backgroundPaint)
        }
        val baseline = bounds.exactCenterY() - (textPaint.ascent() + textPaint.descent()) / 2f
        canvas.drawText(spec.text, bounds.exactCenterX(), baseline, textPaint)
    }

    override fun setAlpha(alpha: Int) {
        textPaint.alpha = alpha
        backgroundPaint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {
        textPaint.colorFilter = colorFilter
        backgroundPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}
