plugins {
    jacoco
}

// Sin dependencias: el dominio es Java puro. Agregar una aquí rompería la regla principal de la arquitectura.

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    violationRules {
        rule {
            limit { counter = "LINE"; minimum = "0.90".toBigDecimal() }
            limit { counter = "BRANCH"; minimum = "0.85".toBigDecimal() }
        }
    }
}

tasks.jacocoTestReport { dependsOn(tasks.test) }

tasks.check { dependsOn(tasks.jacocoTestCoverageVerification, tasks.jacocoTestReport) }
