"""Build the K2 bridge, Go backend and joint compiler from source with JDK tools."""
from pathlib import Path
import shutil
import os
import kmr_sources
import subprocess
import tempfile
from kgo_libs import resolve

def build_compiler(checkout, output, local_jars=None, download=False, version="2.5.0"):
    checkout = checkout.resolve()
    sdk = output / "jvm"
    lib = sdk / "lib"
    cp = resolve(lib, version, local_jars, download)
    sources=[]
    for module in ("goast", "backend", "kgo"):
        for scope in ("main","shared"):
            parent=checkout/"compiler"/module/"src"/scope/"kotlin"
            sources.extend(sorted(str(p.relative_to(checkout)) for p in parent.rglob("*.kt")))
    if version == "2.5.0":
        compat = "compiler/kgo/src/main/kotlin/kgo/frontend/CompilerApi.kt"
        sources[sources.index(compat)] = compat.replace("/main/", "/k25/")
    with tempfile.TemporaryDirectory(dir=lib, prefix="jvm-build-") as tmp:
        tmp=Path(tmp)
        kmr = kmr_sources.assemble(cp, tmp / "kmr")
        cp = cp + os.pathsep + str(kmr)
        classes=tmp/"classes"
        for folder,resource in [("src","gokotlin-stdlib"),("ext","gokotlin-ext")]:
            src=checkout/"stdlib"/folder
            files=sorted(p.relative_to(src) for p in src.rglob("*.kt"))
            for f in files:
                tgt=classes/resource/f
                tgt.parent.mkdir(exist_ok=True,parents=True)
                shutil.copyfile(src / f, tgt)
                if folder == "src" and f.as_posix() == "kotlin/KotlinVersion.kt":
                    components = ",".join(str(int(n)) for n in version.split("."))
                    tgt.write_text(tgt.read_text().replace(
                        "CurrentKotlinVersion(2,5,0)", f"CurrentKotlinVersion({components})"))
            (classes/resource/"index.txt").write_text("".join(f.as_posix()+"\n" for f in files))
        print(f"K2 {version}: compiling {len(sources)} Kotlin sources for the joint compiler",flush=True)
        subprocess.run(["java","--enable-native-access=ALL-UNNAMED","--sun-misc-unsafe-memory-access=allow",
            "-XX:ActiveProcessorCount=4","-Xmx3200m","-cp",cp,"org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
            "-no-reflect","-no-stdlib","-jvm-target","25","-opt-in=org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI",
            "-opt-in=org.jetbrains.kotlin.DeprecatedCompilerApi","-cp",cp,"-d",str(classes),*sources],cwd=checkout,check=True)
        compiler = tmp / "gokotlin-compiler.jar"
        subprocess.run(["jar", "cf", compiler, "-C", classes, "."], check=True)
        # A failed host or backend build must not replace either installed JAR.
        kmr.replace(lib / kmr.name)
        compiler.replace(lib / compiler.name)
    return sdk
