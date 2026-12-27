package com.jobs.androidkotlin.shell

import android.content.Context
import org.json.JSONArray
import java.text.Normalizer
import java.util.Locale

public data class CatalogNode(
    val id: String,
    val title: String,
    val swiftType: String,
    val source: String,
    val section: String,
    val children: List<CatalogNode>,
    val subtitle: String = "",
    val icon: String = "",
    val navigationTitle: String = ""
)

public class Catalog(context: Context) {
    val groups: List<CatalogNode> = context.assets.open("catalog.json").bufferedReader().use {
        parse(JSONArray(it.readText()))
    }
    val byId = groups.asSequence().flatMap(::flatten).associateBy(CatalogNode::id)

    fun search(query: String, translate: (String) -> String): List<CatalogNode> {
        val tokens = normalize(query).trim().split(Regex("\\s+")).filter(String::isNotEmpty)
        if (tokens.isEmpty()) return emptyList()
        fun match(entry: CatalogNode, context: String): List<CatalogNode> {
            val title = "${entry.title} ${translate(entry.title)}"
            val subtitle = "${entry.subtitle} ${translate(entry.subtitle)}"
            val navigation = "${entry.navigationTitle} ${translate(entry.navigationTitle)}"
            val content = normalize("$context $title ${entry.id} ${entry.swiftType} $subtitle $navigation " +
                "${entry.section} ${translate(entry.section)}")
            val result = if (tokens.all(content::contains)) listOf(entry) else emptyList()
            return result + entry.children.flatMap { match(it, "$context $title") }
        }
        return groups.flatMap { group -> group.children.flatMap { match(it, "${group.title} ${translate(group.title)}") } }
    }

    private fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKC).lowercase(Locale.ROOT)

    private fun flatten(node: CatalogNode): Sequence<CatalogNode> =
        sequenceOf(node) + node.children.asSequence().flatMap(::flatten)

    private fun parse(input: JSONArray): List<CatalogNode> = List(input.length()) { index ->
        val item = input.getJSONObject(index)
        val id = item.getString("id")
        CatalogNode(id, item.getString("title"), item.optString("swiftType"),
            item.optString("sourceRelativeToSwift", item.optString("source")), item.optString("section"),
            item.optJSONArray("children")?.let(::parse).orEmpty(), item.optString("subtitle"), item.optString("icon"), item.optString("navigationTitle"))
    }
}
