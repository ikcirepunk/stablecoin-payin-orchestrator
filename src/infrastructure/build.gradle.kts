plugins {
    alias(libs.plugins.spring.boot)
}

dependencies {
    implementation(project(":application"))

    implementation(platform(libs.spring.boot.bom))
    implementation("org.springframework.boot:spring-boot-starter-webflux")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-rabbitmq")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("io.micrometer:context-propagation")
    implementation(libs.resilience4j.circuitbreaker)
    implementation(libs.resilience4j.retry)
    implementation(libs.web3j) {
        // Solo sirve para firmar con AWS, y este servicio no firma.
        exclude(group = "software.amazon.awssdk")
    }
    runtimeOnly("org.postgresql:postgresql")

    // Lombok solo trabaja al compilar: no viaja en el jar ni entra en domain o application.
    compileOnly("org.projectlombok:lombok")
    annotationProcessor(platform(libs.spring.boot.bom))
    annotationProcessor("org.projectlombok:lombok")

    testImplementation("org.springframework.boot:spring-boot-starter-webflux-test")
    testRuntimeOnly(libs.blockhound)
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-rabbitmq")
    testImplementation(libs.archunit)
}

tasks.test {
    // BlockHound hace fallar la prueba si algo bloquea el event loop; desde Java 13 necesita esta opción.
    jvmArgs("-XX:+AllowRedefinitionToAddDeleteMethods")
    // Cada proceso levanta su propio PostgreSQL, así que las clases no comparten datos.
    maxParallelForks = 2
}
