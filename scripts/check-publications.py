"""核对本地 Maven 发布目录、跨模块依赖和 GitHub Release 标签。"""

import os
from pathlib import Path
from zipfile import ZipFile
from xml.etree import ElementTree as ET

GROUP = "com.inkyi.markdown"
REPO = Path("build/maven-local/com/inkyi/markdown")
MODULES = {"editor-core": None, "editor-markdown": "editor-core", "editor-compose": "editor-markdown"}
TARGETS = {"": "jar", "-android": "aar", "-jvm": "jar", "-js": "klib", "-wasm-js": "klib"}
NS = {"": "http://maven.apache.org/POM/4.0.0"}


def require(ok, message):
    if not ok:
        raise SystemExit(message)


# 从本次生成的 POM 取版本，避免误用本地仓库里的旧版本。
version = ET.parse("editor-compose/build/publications/kotlinMultiplatform/pom-default.xml").findtext(
    "version", namespaces=NS
)
require(version and not version.endswith("-SNAPSHOT"), f"Invalid release version: {version}")
tag = os.getenv("RELEASE_TAG")
require(not tag or tag == f"v{version}", f"Expected tag v{version}, got {tag}")
consumer = Path("scripts/publication-test/build.gradle.kts").read_text()
require(f'"{GROUP}:editor-compose:{version}"' in consumer, "Update the publication test dependency")

for module, dependency in MODULES.items():
    for suffix, extension in TARGETS.items():
        artifact = module + suffix
        directory = REPO / artifact / version
        base = f"{artifact}-{version}"
        for ending in (".pom", ".module", "." + extension, "-sources.jar", "-javadoc.jar"):
            path = directory / (base + ending)
            require(path.is_file() and path.stat().st_size, f"Missing or empty: {path}")
        with ZipFile(directory / (base + "-javadoc.jar")) as docs:
            require("README.md" in docs.namelist(), f"{artifact}: missing documentation")
        pom = ET.parse(directory / (base + ".pom"))
        for field, expected in (("groupId", GROUP), ("artifactId", artifact), ("version", version)):
            require(pom.findtext(field, namespaces=NS) == expected, f"{artifact}: invalid {field}")
        for field in ("name", "description", "url", "licenses/license/url", "developers/developer/name",
                      "scm/url", "scm/connection", "scm/developerConnection"):
            require(pom.findtext(field, namespaces=NS), f"{artifact}: missing {field}")
        internal = [
            (dep.findtext("artifactId", namespaces=NS), dep.findtext("version", namespaces=NS))
            for dep in pom.findall("dependencies/dependency", NS)
            if dep.findtext("groupId", namespaces=NS) == GROUP
        ]
        expected = [(dependency + suffix, version)] if dependency else []
        require(internal == expected, f"{artifact}: unexpected dependencies {internal}")

print(f"Verified {len(MODULES) * len(TARGETS)} Maven publications for {version}")
