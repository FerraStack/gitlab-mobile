package com.cboyxd.gitlab

import com.cboyxd.gitlab.data.api.GitLabApiService
import com.cboyxd.gitlab.data.model.GitLabInstance
import com.cboyxd.gitlab.data.storage.DashboardSnapshot
import com.cboyxd.gitlab.data.storage.OfflineSnapshotStore
import com.cboyxd.gitlab.ui.viewmodel.GitLabNotification
import com.cboyxd.gitlab.ui.viewmodel.NotificationType
import com.squareup.moshi.JsonClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.GenericArrayType
import java.lang.reflect.Modifier
import java.lang.reflect.ParameterizedType
import java.lang.reflect.Type
import java.lang.reflect.WildcardType

/**
 * The release build is minified by R8. Moshi reads an enum's constants by field name, and its bundled R8 rule keeps
 * those names only on enums annotated with @JsonClass. An enum that Moshi reaches without the annotation works in
 * debug builds and tests but crashes the release ("Missing field in ..."), as NotificationType did in 1.6.0 on every
 * dashboard refresh.
 */
class MoshiReleaseEnumTest {
  @get:Rule val folder = TemporaryFolder()

  @Test
  fun every_enum_moshi_reaches_keeps_its_constant_names_in_the_release_build() {
    val enums = enumsReachedByMoshi()
    assertTrue("the walk must reach the offline snapshot's NotificationType", NotificationType::class.java in enums)
    val unkept = enums.filterNot { it.isAnnotationPresent(JsonClass::class.java) }.map { it.name }.sorted()
    assertEquals(
      "Annotate these enums with @JsonClass(generateAdapter = false), or R8 renames their constants in release",
      emptyList<String>(),
      unkept,
    )
  }

  @Test
  fun moshis_bundled_rule_is_what_keeps_annotated_enum_constants() {
    val rules = javaClass.classLoader!!.getResources("META-INF/proguard/moshi.pro").toList()
      .joinToString("\n") { it.readText() }
    assertTrue(
      "Moshi no longer ships the rule this app relies on; add an explicit keep rule for its enums",
      Regex("""-keepclassmembers\s+@com\.squareup\.moshi\.JsonClass\s+class\s+\*\s+extends\s+java\.lang\.Enum\s*\{[^}]*<fields>;""")
        .containsMatchIn(rules),
    )
  }

  @Test
  fun offline_snapshot_round_trips_every_notification_type_by_its_declared_name() {
    val store = OfflineSnapshotStore(folder.root)
    val notifications = NotificationType.entries.mapIndexed { index, type -> notification("n$index", type) }

    store.write("account", DashboardSnapshot(savedAtMs = 1L, notifications = notifications))

    assertEquals(notifications, store.read("account")?.notifications)
    val stored = File(folder.root, "account.json").readText()
    NotificationType.entries.forEach { assertTrue("stored as ${it.name}", stored.contains("\"type\":\"${it.name}\"")) }
  }

  @Test
  fun offline_snapshot_with_an_unknown_notification_type_is_dropped_not_thrown() {
    val store = OfflineSnapshotStore(folder.root)
    store.write("account", DashboardSnapshot(savedAtMs = 1L, notifications = listOf(notification("n0", NotificationType.ISSUE))))
    val file = File(folder.root, "account.json")
    file.writeText(file.readText().replace("\"type\":\"ISSUE\"", "\"type\":\"bb2\""))

    assertNull(store.read("account"))
  }

  private fun notification(id: String, type: NotificationType) = GitLabNotification(
    id = id,
    type = type,
    title = "Title $id",
    projectPath = "group/project",
    authorName = "Author",
    authorUsername = "author",
    authorAvatarUrl = null,
    timestamp = "2026-12-08T00:00:00Z",
    isUnread = true,
    actionName = "mentioned",
    targetType = "Issue",
    targetProjectId = 1L,
    targetIid = 2L,
    targetUrl = null,
  )

  /**
   * Every enum Moshi can (de)serialize: walks the app's Moshi roots (the offline snapshot, saved accounts and every
   * API call's request and response types) through the fields of the app's own classes.
   */
  private fun enumsReachedByMoshi(): Set<Class<*>> {
    val roots = mutableListOf<Type>(DashboardSnapshot::class.java, GitLabInstance::class.java)
    GitLabApiService::class.java.declaredMethods.forEach { method ->
      roots += method.genericReturnType
      roots += method.genericParameterTypes
    }
    val seen = mutableSetOf<Type>()
    val enums = mutableSetOf<Class<*>>()
    fun visit(type: Type) {
      if (!seen.add(type)) return
      when (type) {
        is ParameterizedType -> { visit(type.rawType); type.actualTypeArguments.forEach(::visit) }
        is WildcardType -> { type.upperBounds.forEach(::visit); type.lowerBounds.forEach(::visit) }
        is GenericArrayType -> visit(type.genericComponentType)
        is Class<*> -> when {
          type.isArray -> visit(type.componentType!!)
          type.isEnum -> enums += type
          type.name.startsWith("com.cboyxd.gitlab.") && !type.isInterface -> {
            var current: Class<*>? = type
            while (current != null && current.name.startsWith("com.cboyxd.gitlab.")) {
              current.declaredFields
                .filterNot { Modifier.isStatic(it.modifiers) || Modifier.isTransient(it.modifiers) }
                .forEach { visit(it.genericType) }
              current = current.superclass
            }
          }
        }
      }
    }
    roots.forEach(::visit)
    return enums
  }
}
