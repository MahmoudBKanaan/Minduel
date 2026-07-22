package com.minduel.buildlogic
import org.gradle.api.Plugin
import org.gradle.api.Project
class MinduelAndroidFeatureConventionPlugin:Plugin<Project>{
 override fun apply(target:Project)=with(target){
  pluginManager.apply("minduel.android.library.compose")
  pluginManager.apply("minduel.android.hilt")
 }
}
