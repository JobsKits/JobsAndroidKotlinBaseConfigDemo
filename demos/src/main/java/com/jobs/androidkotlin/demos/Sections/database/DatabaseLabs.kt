package com.jobs.androidkotlin.demos

import com.jobs.clipboard.JobsClipboard
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.text.InputType
import android.util.Log
import android.widget.Toast
import java.util.concurrent.Executors

internal object DatabaseLabs {
    val IDS = setOf("JobsCoreDataDemoVC", "FMDBDemoVC", "JobsRealmDemoVC", "WCDBDemoVC", "ObjectBoxDemoVC")
    private data class Person(val id: Long, val name: String, val age: Int)
    private data class Screen(val title: String, val file: String)
    private val screens = mapOf(
        "JobsCoreDataDemoVC" to Screen("Core Data", "core-data.sqlite"), "FMDBDemoVC" to Screen("FMDB", "fmdb.sqlite"),
        "JobsRealmDemoVC" to Screen("Realm", "realm.sqlite"), "WCDBDemoVC" to Screen("WCDB", "wcdb.sqlite"),
        "ObjectBoxDemoVC" to Screen("ObjectBox", "object-box.sqlite")
    )

    private class MissingRecord : IllegalStateException("没有找到原记录")

    private class PeopleStore(context: Context, filename: String) : SQLiteOpenHelper(context, filename, null, 2) {
        init { setWriteAheadLoggingEnabled(true) }
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE person (_id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, age INTEGER NOT NULL CHECK (age BETWEEN 0 AND 150))")
        }
        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion == 1) {
                db.execSQL("ALTER TABLE person RENAME TO person_v1")
                onCreate(db)
                db.execSQL("INSERT INTO person (_id, name, age) SELECT _id, name, age FROM person_v1")
                db.execSQL("DROP TABLE person_v1")
            }
        }
        fun query(): List<Person> = readableDatabase.query("person", arrayOf("_id", "name", "age"), null, null, null, null, "_id DESC").use { cursor ->
            buildList { while (cursor.moveToNext()) add(Person(cursor.getLong(0), cursor.getString(1), cursor.getInt(2))) }
        }
        fun save(id: Long?, name: String, age: Int) {
            val values = ContentValues().apply { put("name", name); put("age", age) }
            if (id == null) writableDatabase.insertOrThrow("person", null, values)
            else if (writableDatabase.update("person", values, "_id = ?", arrayOf(id.toString())) != 1) {
                throw MissingRecord()
            }
        }
        fun delete(id: Long) { writableDatabase.delete("person", "_id = ?", arrayOf(id.toString())) }
        fun clear() { writableDatabase.delete("person", null, null) }
    }

    fun render(panel: DemoPanel, id: String) {
        val screen = screens.getValue(id)
        val store = PeopleStore(panel.activity.applicationContext, screen.file)
        val worker = Executors.newSingleThreadExecutor()
        val path = panel.activity.getDatabasePath(screen.file).absolutePath
        panel.title(screen.title)
        panel.caption("Android SQLite · WAL")
        panel.action("复制数据库路径") {
            val copied = JobsClipboard.copy(panel.activity, "SQLite", path)
            Toast.makeText(panel.activity, panel.localize(if (copied) "复制成功" else "复制失败"), Toast.LENGTH_SHORT).show()
        }
        panel.caption(path).setTextIsSelectable(true)
        val rows = panel.ui.vertical()
        val status = panel.ui.text("", 14)
        fun refresh(operation: () -> Unit = {}, message: String? = null) {
            worker.execute {
                val result = runCatching { operation(); store.query() }
                panel.activity.runOnUiThread {
                    if (!panel.active) return@runOnUiThread
                    result.onSuccess { records ->
                        status.text = listOfNotNull(message?.let(panel::localize), "${panel.localize("记录数量")} ${records.size}").joinToString(" · ")
                        rows.removeAllViews()
                        if (records.isEmpty()) rows.addView(panel.ui.text(panel.localize("暂无数据"), 14))
                        records.forEach { record ->
                            rows.addView(panel.button("#${record.id}  ${record.name}  ·  ${record.age}") {
                                panel.dialog().setTitle(record.name)
                                    .setItems(arrayOf(panel.localize("编辑"), panel.localize("删除"))) { _, selected ->
                                        if (selected == 0) edit(panel, record) { name, age -> refresh({ store.save(record.id, name, age) }, "已保存") }
                                        else refresh({ store.delete(record.id) }, "已删除")
                                    }.show()
                            }, panel.layoutParams())
                        }
                    }.onFailure { error ->
                        if (error !is MissingRecord) Log.e("DatabaseLabs", "SQLite", error)
                        status.text = panel.localize(if (error is MissingRecord) "没有找到原记录" else "数据库操作失败")
                    }
                }
            }
        }
        panel.pair("新增" to { edit(panel, null) { name, age -> refresh({ store.save(null, name, age) }, "已保存") } },
            "查询" to { refresh(message = "查询完成") })
        panel.action("清空") {
            panel.dialog().setTitle(panel.localize("清空数据库"))
                .setNegativeButton(panel.localize("取消"), null).setPositiveButton(panel.localize("确定")) { _, _ ->
                    refresh({ store.clear() }, "已清空")
                }.show()
        }
        panel.add(status)
        panel.add(rows)
        panel.cleanup { worker.execute { store.close() }; worker.shutdown() }
        refresh()
    }

    private fun edit(panel: DemoPanel, person: Person?, done: (String, Int) -> Unit) {
        val form = panel.ui.vertical().apply { setPadding(panel.ui.dp(18), panel.ui.dp(8), panel.ui.dp(18), 0) }
        val name = panel.input("姓名", person?.name.orEmpty()).apply { isSingleLine = true }
        val age = panel.input("年龄", (person?.age ?: 18).toString()).apply { inputType = InputType.TYPE_CLASS_NUMBER; isSingleLine = true }
        form.addView(name)
        form.addView(age, panel.layoutParams().apply { topMargin = panel.ui.dp(8) })
        val dialog = panel.dialog().setTitle(panel.localize(if (person == null) "新增" else "编辑"))
            .setView(form).setNegativeButton(panel.localize("取消"), null).setPositiveButton(panel.localize("保存"), null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val label = name.text.toString().trim()
                val years = age.text.toString().toIntOrNull()
                when {
                    label.isEmpty() -> name.error = panel.localize("请输入姓名")
                    years == null || years !in 0..150 -> age.error = panel.localize("请输入 0–150 的年龄")
                    else -> { done(label, years); dialog.dismiss() }
                }
            }
        }
        dialog.show()
    }
}
