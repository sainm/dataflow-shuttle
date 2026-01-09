plugins {
    java
    application
}

group = "io.github.sainm"
version = "1.0.0-SNAPSHOT"

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // JDBC Drivers
    implementation("com.mysql:mysql-connector-j:8.2.0")
    implementation("org.postgresql:postgresql:42.7.1")
    implementation("com.oracle.database.jdbc:ojdbc11:23.3.0.23.09")
    implementation("com.microsoft.sqlserver:mssql-jdbc:12.4.2.jre11")
    implementation("com.h2database:h2:2.2.224")
    
    // Connection Pool
    implementation("com.zaxxer:HikariCP:5.1.0")
    
    // JSON Processing
    implementation("com.fasterxml.jackson.core:jackson-databind:2.16.1")
    implementation("com.fasterxml.jackson.datatype:jackson-datatype-jsr310:2.16.1")
    
    // YAML Configuration
    implementation("org.yaml:snakeyaml:2.2")
    
    // CLI
    implementation("info.picocli:picocli:4.7.5")
    annotationProcessor("info.picocli:picocli-codegen:4.7.5")
    
    // Logging
    implementation("org.slf4j:slf4j-api:2.0.11")
    implementation("ch.qos.logback:logback-classic:1.4.14")
    
    // Testing
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.1")
    testImplementation("net.jqwik:jqwik:1.8.2")
    testImplementation("org.testcontainers:testcontainers:1.19.3")
    testImplementation("org.testcontainers:mysql:1.19.3")
    testImplementation("org.testcontainers:postgresql:1.19.3")
    testImplementation("org.testcontainers:junit-jupiter:1.19.3")
    testImplementation("org.assertj:assertj-core:3.25.1")
}

application {
    mainClass.set("io.github.sainm.dbtool.DbToolApplication")
}

tasks.test {
    useJUnitPlatform()
    // Property-based tests minimum 100 iterations
    systemProperty("jqwik.tries.default", "100")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}
