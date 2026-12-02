package com.solidkey.painpoints.image.loading

import androidx.compose.runtime.Composable

@Composable
actual fun loadSVGFromUrl(url: String, targetWidth: Float, targetHeight: Float, onResult: (OGParsedSVGResult?) -> Unit) {
    onResult(null) // TODO: implement via fetch + parseSVGDocument
}

@Composable
actual fun loadSVGFromPath(path: String, targetWidth: Float, targetHeight: Float, onResult: (OGParsedSVGResult?) -> Unit) {
    onResult(null) // No local file system on web
}

@Composable
actual fun loadSVGFromResource(resource: String, targetWidth: Float, targetHeight: Float, onResult: (OGParsedSVGResult?) -> Unit) {
    onResult(null) // Bundle resources not supported on web via this API
}

@Composable
actual fun getDefaultSVGPath(svgName: String): String = svgName

@Composable
actual fun seedSvgFile(fileName: String, content: String, onReady: (String?) -> Unit) {
    onReady(null) // No file system on web
}
