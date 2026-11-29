package com.ereaderjf.reader.toc

/**
 * Una entrada del índice ya aplanada, lista para una lista con sangría.
 *
 * Es Kotlin puro (sin Readium ni Android): `href` es el texto del enlace tal
 * cual lo da Readium (`link.href.toString()`), así la lógica se puede probar
 * en la JVM. Los `Url`/`Href` de Readium usan `android.net.Uri` por dentro y
 * no funcionan en tests unitarios.
 *
 * @param title `null` si el libro no da título (la UI pone "Sin título").
 * @param level 0 para los capítulos de primer nivel, 1 para sus hijos, etc.
 */
data class TocEntry(
    val title: String?,
    val href: String,
    val level: Int,
)

/** Un nodo del árbol con su profundidad. */
data class FlatNode<T>(val node: T, val level: Int)

/**
 * Aplana un árbol en orden de lectura (recorrido en profundidad: el padre y
 * luego sus hijos, antes que el siguiente hermano), anotando el nivel.
 *
 * Es genérico para testearlo con un árbol falso; en la app se usa con los
 * `Link` de `publication.tableOfContents` y `Link.children`.
 */
fun <T> flattenTree(roots: List<T>, children: (T) -> List<T>): List<FlatNode<T>> {
    val result = mutableListOf<FlatNode<T>>()

    fun visit(nodes: List<T>, level: Int) {
        for (node in nodes) {
            result += FlatNode(node, level)
            visit(children(node), level + 1)
        }
    }

    visit(roots, level = 0)
    return result
}
