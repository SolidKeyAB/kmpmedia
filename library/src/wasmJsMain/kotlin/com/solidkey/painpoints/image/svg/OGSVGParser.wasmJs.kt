package com.solidkey.painpoints.image.svg

import com.solidkey.painpoints.image.svg.animation.OGSVGAnimation

actual class OGSVGDocument actual constructor(svgContent: String) {
    actual val root: OGSVGElement = parseXml(svgContent)
}

actual class OGSVGElement(
    private val elementName: String,
    private val attrs: MutableMap<String, String>,
    internal val mutableChildren: MutableList<OGSVGElement> = mutableListOf()
) {
    actual val tagName: String = elementName
    actual val children: List<OGSVGElement> get() = mutableChildren
    actual var animations: MutableList<OGSVGAnimation>? = null

    actual fun getAttribute(name: String): String? = attrs[name]
    actual fun getAllAttributes(): MutableMap<String, String> = attrs
    actual fun setAttribute(name: String, value: String) { attrs[name] = value }
}

actual fun parseSVGDocument(svgContent: String): OGSVGDocument = OGSVGDocument(svgContent)

// Minimal pull-parser — no external DOM/XML dep needed
private fun parseXml(xml: String): OGSVGElement {
    val root = OGSVGElement("svg", mutableMapOf())
    val stack = ArrayDeque<OGSVGElement>()
    stack.addLast(root)

    val tagRe = Regex("""<(/?)([a-zA-Z][a-zA-Z0-9:._-]*)([^>]*?)(/?)>""")
    val attrRe = Regex("""([a-zA-Z][a-zA-Z0-9:._-]*)=["']([^"']*)["']""")

    for (match in tagRe.findAll(xml)) {
        val closing = match.groupValues[1] == "/"
        val name = match.groupValues[2].lowercase()
        val attrsRaw = match.groupValues[3]
        val selfClosing = match.groupValues[4] == "/"

        if (name in setOf("?xml", "!--", "!doctype")) continue

        if (!closing) {
            val attrs = attrRe.findAll(attrsRaw)
                .associate { it.groupValues[1] to it.groupValues[2] }
                .toMutableMap()
            val element = OGSVGElement(name, attrs)
            if (stack.isNotEmpty()) {
                stack.last().mutableChildren.add(element)
            }
            if (!selfClosing) stack.addLast(element)
        } else {
            if (stack.size > 1) stack.removeLast()
        }
    }
    return root
}
