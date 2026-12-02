plugins {
  id("lemonadecode.kmp.library")
}

kotlin {
  sourceSets {
    commonMain.dependencies {
      api(projects.platform.core)
      implementation(projects.platform.architectureCore)
    }
    getByName("desktopMain").dependencies {
      // Asks macOS whether a folder is a package before opening it; see MacFolderQuery.
      implementation(libs.jna)
    }
  }
}
