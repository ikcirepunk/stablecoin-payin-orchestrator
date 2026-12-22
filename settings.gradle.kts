rootProject.name = "payin-orchestrator"

include("domain", "application", "infrastructure")

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories { mavenCentral() }
}
