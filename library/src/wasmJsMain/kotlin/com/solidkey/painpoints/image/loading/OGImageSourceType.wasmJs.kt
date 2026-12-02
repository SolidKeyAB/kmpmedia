package com.solidkey.painpoints.image.loading

import androidx.compose.runtime.Composable
import com.solidkey.painpoints.source.OGSourceFormat
import com.solidkey.painpoints.source.OGSourceType

actual class OGImageFileType actual constructor(
    source: String,
    private val format: OGSourceFormat,
    private val onUnsupportedFormat: ((OGSourceFormat) -> Unit)?
) : OGSourceType(source, OGSourceType.SourceType.FILE) {
    @Composable
    override fun getLocation(): String? {
        onUnsupportedFormat?.invoke(format)
        return null // No local file system on web
    }
}

actual class OGImageResourceFileType actual constructor(
    source: String,
    private val format: OGSourceFormat,
    private val onUnsupportedFormat: ((OGSourceFormat) -> Unit)?
) : OGSourceType(source, OGSourceType.SourceType.RESOURCE) {
    @Composable
    override fun getLocation(): String? {
        onUnsupportedFormat?.invoke(format)
        return null // Bundle resources not supported on web via this API
    }
}
