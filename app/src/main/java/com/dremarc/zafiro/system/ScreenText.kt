package com.dremarc.zafiro.system

/** Abstracción mínima de un nodo de pantalla para poder aplanar texto sin depender de Android. */
interface ScreenTextNode {
    val text: CharSequence?
    val contentDescription: CharSequence?
    val isVisible: Boolean

    /** Campos de contraseña: nunca se leen. */
    val isSensitive: Boolean
    val childCount: Int
    fun child(index: Int): ScreenTextNode?
    fun release() {}
}

object ScreenText {
    const val MAX_CHARS = 8000
    private const val MAX_DEPTH = 40

    /** Texto visible del árbol, una línea por elemento, sin repetidos consecutivos y con tope de tamaño. */
    fun flatten(root: ScreenTextNode?, maxChars: Int = MAX_CHARS): String {
        if (root == null) return ""
        val lines = ArrayList<String>()
        var size = 0
        fun walk(node: ScreenTextNode, depth: Int) {
            if (depth > MAX_DEPTH || size >= maxChars || !node.isVisible || node.isSensitive) return
            val label = (node.text?.toString()?.takeIf { it.isNotBlank() }
                ?: node.contentDescription?.toString())?.trim().orEmpty()
            if (label.isNotEmpty() && label != lines.lastOrNull()) {
                lines += label
                size += label.length + 1
            }
            for (i in 0 until node.childCount) {
                val child = node.child(i) ?: continue
                try {
                    walk(child, depth + 1)
                } finally {
                    child.release()
                }
            }
        }
        walk(root, 0)
        val joined = lines.joinToString("\n")
        return if (joined.length > maxChars) joined.take(maxChars) else joined
    }
}
