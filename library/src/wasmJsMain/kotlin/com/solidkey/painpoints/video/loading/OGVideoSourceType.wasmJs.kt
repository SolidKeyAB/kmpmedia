package com.solidkey.painpoints.video.loading

import androidx.compose.runtime.Composable
import com.solidkey.painpoints.source.OGSourceFormat
import com.solidkey.painpoints.source.OGSourceType

actual class OGVideoFileType actual constructor(
    source: String,
    private val onUnsupportedFormat: ((OGSourceFormat) -> Unit)?
) : OGSourceType(source, OGSourceType.SourceType.FILE) {
    @Composable
    override fun getLocation(): String? {
        onUnsupportedFormat?.invoke(object : OGSourceFormat { override val extension = "mp4" })
        return null // No local file system on web
    }
}

actual class OGIVideoResourceFileType actual constructor(
    source: String,
    private val onUnsupportedFormat: ((OGSourceFormat) -> Unit)?
) : OGSourceType(source, OGSourceType.SourceType.RESOURCE) {
    @Composable
    override fun getLocation(): String? {
        onUnsupportedFormat?.invoke(object : OGSourceFormat { override val extension = "mp4" })
        return null // Bundle resources not supported on web via this API
    }
}
