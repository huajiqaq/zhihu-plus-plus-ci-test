/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/** JavaFX 的平台 classifier 同时选择类与 JNI；共享模块只编译，桌面宿主提供运行时。 */
class JavaFxConventionPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val versions = project.extensions.getByType(VersionCatalogsExtension::class.java).named("libs")
        val platform = project.providers.systemProperty("os.name")
            .zip(project.providers.systemProperty("os.arch")) { name, arch ->
                val arm64 = arch == "aarch64" || arch == "arm64"
                when {
                    name.startsWith("Mac", ignoreCase = true) -> if (arm64) "mac-aarch64" else "mac"
                    name.startsWith("Windows", ignoreCase = true) -> "win"
                    else -> if (arm64) "linux-aarch64" else "linux"
                }
            }
        val modules = versions.findBundle("javafx").get().get().map { module ->
            project.dependencies.variantOf(project.providers.provider { module }) { variant ->
                variant.classifier(platform.get())
            }
        }
        project.plugins.withId("org.jetbrains.kotlin.multiplatform") {
            project.extensions.configure(KotlinMultiplatformExtension::class.java) { kotlin ->
                kotlin.sourceSets.configureEach { sourceSet ->
                    val configuration = when (sourceSet.name) {
                        "jvmMain" -> sourceSet.compileOnlyConfigurationName
                        "jvmTest" -> sourceSet.implementationConfigurationName
                        else -> return@configureEach
                    }
                    modules.forEach { project.dependencies.add(configuration, it) }
                }
            }
        }
        project.plugins.withId("org.jetbrains.kotlin.jvm") {
            modules.forEach { project.dependencies.add("runtimeOnly", it) }
        }
    }
}
