package com.ereaderjf.reader.toc

import org.junit.Assert.assertEquals
import org.junit.Test

class TocFlattenTest {

    /** Árbol falso: no hace falta Readium para probar el aplanado. */
    private data class Node(val name: String, val children: List<Node> = emptyList())

    private fun flatten(vararg roots: Node) =
        flattenTree(roots.toList()) { it.children }.map { it.node.name to it.level }

    @Test
    fun `empty tree gives empty list`() {
        assertEquals(emptyList<Pair<String, Int>>(), flatten())
    }

    @Test
    fun `flat list keeps order at level zero`() {
        assertEquals(
            listOf("a" to 0, "b" to 0, "c" to 0),
            flatten(Node("a"), Node("b"), Node("c")),
        )
    }

    @Test
    fun `children come right after their parent with one more level`() {
        val tree = arrayOf(
            Node(
                "Parte 1",
                listOf(
                    Node("Cap 1", listOf(Node("1.1"), Node("1.2"))),
                    Node("Cap 2"),
                ),
            ),
            Node("Parte 2", listOf(Node("Cap 3"))),
        )
        assertEquals(
            listOf(
                "Parte 1" to 0,
                "Cap 1" to 1,
                "1.1" to 2,
                "1.2" to 2,
                "Cap 2" to 1,
                "Parte 2" to 0,
                "Cap 3" to 1,
            ),
            flatten(*tree),
        )
    }
}
