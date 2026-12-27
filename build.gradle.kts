import com.android.build.api.dsl.LibraryExtension

plugins {
    alias(libs.plugins.android.library)
    `maven-publish`
    signing
}

group = "io.github.xunyyds"
version = "1.0.4"

extensions.configure<LibraryExtension> {
    namespace = "bsh"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = true
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

dependencies {
    implementation(libs.dalvik.dx)
    testImplementation(libs.junit)
}

val hasCentralCredentials = providers.environmentVariable("SONATYPE_USERNAME").isPresent

publishing {
    publications {
        register<MavenPublication>("release") {
            artifactId = "beanshell"
            afterEvaluate {
                from(components["release"])
            }
            pom {
                name.set("BeanShell")
                description.set("Java 动态脚本引擎 BeanShell 的独立维护版本")
                url.set("https://github.com/xunyyds/BeanShell")
                licenses {
                    license {
                        name.set("The Apache License, Version 2.0")
                        url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                    }
                }
                scm {
                    url.set("https://github.com/xunyyds/BeanShell")
                    connection.set("scm:git:https://github.com/xunyyds/BeanShell.git")
                }
            }
        }
    }
    repositories {
        maven {
            name = "local"
            url = uri(rootProject.layout.buildDirectory.dir("maven-repo"))
        }
        maven {
            name = "github"
            url = uri("https://maven.pkg.github.com/xunyyds/BeanShell")
            credentials {
                username = providers.environmentVariable("GITHUB_USER").orNull
                password = providers.environmentVariable("GITHUB_TOKEN").orNull
            }
        }
        if (hasCentralCredentials) {
            maven {
                name = "central"
                url = uri("https://s01.oss.sonatype.org/service/local/staging/deploy/maven2/")
                credentials {
                    username = providers.environmentVariable("SONATYPE_USERNAME").orNull
                    password = providers.environmentVariable("SONATYPE_PASSWORD").orNull
                }
            }
        }
    }
}

signing {
    val signingKey = providers.environmentVariable("SIGNING_KEY").orNull
    val signingPassword = providers.environmentVariable("SIGNING_PASSWORD").orNull
    if (signingKey != null && signingPassword != null) {
        useInMemoryPgpKeys(signingKey, signingPassword)
        sign(publishing.publications["release"])
    }
}

tasks.withType<PublishToMavenRepository>().configureEach {
    dependsOn(tasks.named("lintRelease"))
}
