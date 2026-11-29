package com.puremail.app.ui.detail

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.MotionEvent
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.puremail.core.mailengine.HtmlSanitizer
import java.io.File
import java.io.FileInputStream
import kotlin.math.ceil

/**
 * 安全 HTML 邮件正文渲染组件（对标 Proton ZoomableWebView + Thunderbird）：
 * - 宽邮件（如 600px 固定表格营销邮件）通过 useWideViewPort + loadWithOverviewMode 自动等比缩放到屏宽，不裁切右侧；
 * - 支持双指捏合自由缩放，放大或横向可滚时自动请求外层 HorizontalPager 不抢占手势，未放大时单指左右滑仍可顺滑切上下封；
 * - 实时同步实际内容高度（上限 12000dp）防止长图截断；
 * - 拦截 cid: 内嵌图流式返回本地缓存，支持护眼夜间阅读与外链安全确认。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SafeHtmlWebView(
    rawHtml: String,
    allowRemoteImages: Boolean,
    darkReadingMode: Boolean = false,
    onResolveCidResource: ((contentId: String) -> Pair<File, String>?)? = null,
    onExternalLinkClick: ((url: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val sanitized = remember(rawHtml, allowRemoteImages) {
        HtmlSanitizer.sanitize(rawHtml, blockRemoteImages = !allowRemoteImages)
    }
    val wrappedHtml = remember(sanitized.safeHtml, darkReadingMode) {
        buildResponsiveHtmlDocument(sanitized.safeHtml, darkReadingMode)
    }
    val density = LocalDensity.current.density
    var measuredHeightDp by remember(rawHtml) { mutableIntStateOf(320) }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .height(measuredHeightDp.coerceIn(180, 12_000).dp),
        factory = { ctx ->
            object : WebView(ctx) {
                private var lastDownX = 0f

                fun readVerticalRangePx(): Int = computeVerticalScrollRange()

                override fun onTouchEvent(event: MotionEvent): Boolean {
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            lastDownX = event.x
                            // 若当前页面本身存在横向溢出可滚，先允许 WebView 响应，边缘处再交还给外层 Pager
                            if (canScrollHorizontally(-1) || canScrollHorizontally(1)) {
                                parent?.requestDisallowInterceptTouchEvent(true)
                            }
                        }
                        MotionEvent.ACTION_POINTER_DOWN -> {
                            // 双指捏合缩放：立刻禁止外层 HorizontalPager / LazyColumn 拦截手势
                            parent?.requestDisallowInterceptTouchEvent(true)
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (event.pointerCount >= 2) {
                                parent?.requestDisallowInterceptTouchEvent(true)
                            } else {
                                val dx = event.x - lastDownX
                                val scrollingRightToLeft = dx < 0
                                val canWebScrollDir = if (scrollingRightToLeft) {
                                    canScrollHorizontally(1)
                                } else {
                                    canScrollHorizontally(-1)
                                }
                                // 只有 WebView 还能往当前方向横滚时才拦截；滚到边缘后自动放行给 HorizontalPager 切上下封邮件
                                parent?.requestDisallowInterceptTouchEvent(canWebScrollDir)
                            }
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            parent?.requestDisallowInterceptTouchEvent(false)
                        }
                    }
                    return super.onTouchEvent(event)
                }
            }.apply {
                setLayerType(WebView.LAYER_TYPE_NONE, null)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = true
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.domStorageEnabled = false
                settings.loadsImagesAutomatically = true
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                // 关键：宽邮件自动等比缩小完整适应屏宽，同时保留自由双指缩放能力
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.userAgentString = settings.userAgentString
                    ?.replace("; wv)", ")")
                    ?.replace("Version/4.0 ", "")
                    ?: settings.userAgentString

                val selfWebView = this
                fun syncRealHeight() {
                    selfWebView.post {
                        val contentH = selfWebView.contentHeight
                        val scrollRangeDp = if (density > 0f) {
                            ceil(selfWebView.readVerticalRangePx() / density).toInt()
                        } else {
                            0
                        }
                        val best = maxOf(contentH, scrollRangeDp)
                        if (best > 0) {
                            val target = (best + 36).coerceIn(180, 12_000)
                            if (target != measuredHeightDp) {
                                measuredHeightDp = target
                            }
                        }
                    }
                }

                webViewClient = object : WebViewClient() {
                    override fun onLoadResource(view: WebView?, url: String?) {
                        super.onLoadResource(view, url)
                        selfWebView.postDelayed({ syncRealHeight() }, 200L)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        syncRealHeight()
                        listOf(300L, 800L, 1600L, 3000L, 5000L).forEach { delayMs ->
                            selfWebView.postDelayed({ syncRealHeight() }, delayMs)
                        }
                    }

                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): WebResourceResponse? {
                        val uri = request?.url ?: return null
                        if (uri.scheme.equals("cid", ignoreCase = true)) {
                            val cid = uri.schemeSpecificPart?.trim()?.trim('<', '>') ?: return null
                            val resolved = onResolveCidResource?.invoke(cid) ?: return null
                            val (file, mimeType) = resolved
                            if (!file.exists()) return null
                            return runCatching {
                                WebResourceResponse(
                                    mimeType.ifBlank { "image/png" },
                                    null,
                                    200,
                                    "OK",
                                    mapOf("Cache-Control" to "no-store"),
                                    FileInputStream(file),
                                )
                            }.getOrNull()
                        }
                        return null
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?,
                    ): Boolean {
                        val url = request?.url?.toString() ?: return true
                        if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("mailto:")) {
                            if (onExternalLinkClick != null) {
                                onExternalLinkClick(url)
                            } else {
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                        addCategory(Intent.CATEGORY_BROWSABLE)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT)
                                    }
                                    ctx.startActivity(intent)
                                }
                            }
                        }
                        return true
                    }

                    override fun onRenderProcessGone(
                        view: WebView?,
                        detail: RenderProcessGoneDetail?,
                    ): Boolean = true
                }
            }
        },
        update = { webView ->
            webView.settings.blockNetworkLoads = !allowRemoteImages
            webView.settings.blockNetworkImage = !allowRemoteImages
            val previousLoaded = webView.tag as? Triple<*, *, *>
            val currentPayload = Triple(wrappedHtml, allowRemoteImages, darkReadingMode)
            if (previousLoaded != currentPayload) {
                webView.tag = currentPayload
                webView.loadDataWithBaseURL(
                    "https://puremail.local/",
                    wrappedHtml,
                    "text/html",
                    "UTF-8",
                    null,
                )
            }
        },
    )
}

private fun buildResponsiveHtmlDocument(bodyHtml: String, darkReadingMode: Boolean): String {
    val darkFilterCss = if (darkReadingMode) {
        """
            html {
                background-color: #16181D !important;
                filter: invert(0.92) hue-rotate(180deg);
            }
            img, video, picture, svg {
                filter: invert(1) hue-rotate(180deg);
            }
        """.trimIndent()
    } else {
        ""
    }
    // 注意：不写死 initial-scale=1.0 且不设 overflow-x: hidden，
    // 让 WebView 的 loadWithOverviewMode 自动等比缩放宽邮件（如 600px 表格）完整贴合屏宽，并保留用户双指缩放与拖动能力。
    val headInject = """
        <meta name="referrer" content="no-referrer" />
        <meta name="viewport" content="width=device-width, user-scalable=yes, maximum-scale=5.0" />
        <style>
            $darkFilterCss
            html, body {
                margin: 0;
                padding: 4px;
                font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                font-size: 15px;
                line-height: 1.6;
                color: #1F2329;
                overflow-wrap: break-word;
                word-wrap: break-word;
            }
            img, video {
                max-width: 100%;
                height: auto;
            }
            pre, code {
                white-space: pre-wrap;
                word-break: break-all;
            }
            blockquote {
                margin: 8px 0;
                padding-left: 12px;
                border-left: 3px solid #D0D7DE;
                color: #57606A;
            }
        </style>
    """.trimIndent()
    // 移除原邮件或 HtmlSanitizer 中可能写死 initial-scale=1.0 的旧 viewport 标签，防止阻断等比缩放
    val cleanedBody = bodyHtml.replace(
        Regex("<meta[^>]*name=[\"']viewport[\"'][^>]*>", RegexOption.IGNORE_CASE),
        "",
    )
    return if (cleanedBody.contains("<html", ignoreCase = true)) {
        if (cleanedBody.contains("<head>", ignoreCase = true)) {
            cleanedBody.replaceFirst(Regex("<head>", RegexOption.IGNORE_CASE), "<head>$headInject")
        } else {
            "<html><head>$headInject</head><body>$cleanedBody</body></html>"
        }
    } else {
        "<!DOCTYPE html><html><head>$headInject</head><body>$cleanedBody</body></html>"
    }
}
