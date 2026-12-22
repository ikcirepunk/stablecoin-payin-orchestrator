rootProject.name = "payin-orchestrator"

// Los módulos viven en src/, pero conservan nombres cortos: :domain, :application e :infrastructure.
listOf("domain", "application", "infrastructure").forEach { module ->
    include(module)
    project(":$module").projectDir = file("src/$module")
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories { mavenCentral() }
}
