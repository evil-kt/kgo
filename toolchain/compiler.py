"""Build the K2 bridge, Go backend and joint compiler from source with JDK tools."""
from pathlib import Path
import shutil
import subprocess
import tempfile
from kgo_libs import resolve

def build_compiler(checkout, output, local_jars=None, download=False, version="2.5.0"):
    checkout = checkout.resolve()
    sdk = output / "jvm"
    lib = sdk / "lib"
    cp = resolve(lib, version, local_jars, download)
    sources=[]
    for module in ("frontend-bridge","goast","backend","driver","kgo"):
        for scope in ("main","shared"):
            parent=checkout/"compiler"/module/"src"/scope/"kotlin"
            sources.extend(sorted(str(p.relative_to(checkout)) for p in parent.rglob("*.kt")))
    if version == "2.5.0":
        compat = "compiler/frontend-bridge/src/main/kotlin/gokotlin/frontend/CompilerApi.kt"
        sources[sources.index(compat)] = compat.replace("/main/", "/k25/")
    with tempfile.TemporaryDirectory(prefix="jvm-build-") as tmp:
        tmp=Path(tmp)
        classes=tmp/"classes"
        for folder,resource in [("src","gokotlin-stdlib"),("ext","gokotlin-ext")]:
            src=checkout/"stdlib"/folder
            files={p.relative_to(src) for p in src.rglob("*.kt")}
            overrides = checkout / "stdlib/kgo"
            if folder == "src":
                # Native-only declarations are invisible to the legacy frontend.
                files.update(p.relative_to(overrides) for p in (overrides / "kotlin").rglob("*.kt"))
            files=sorted(files)
            for f in files:
                tgt=classes/resource/f
                tgt.parent.mkdir(exist_ok=True,parents=True)
                override = (overrides if folder == "src" else overrides / "ext") / f
                shutil.copyfile(override if override.is_file() else src / f, tgt)
                if folder == "src" and f.as_posix() == "kotlin/KotlinVersion.kt":
                    components = ",".join(str(int(n)) for n in version.split("."))
                    tgt.write_text(tgt.read_text().replace(
                        "CurrentKotlinVersion(2,5,0)", f"CurrentKotlinVersion({components})"))
            (classes/resource/"index.txt").write_text("".join(f.as_posix()+"\n" for f in files))
        print(f"K2 {version}: compiling {len(sources)} Kotlin sources for the JVM driver",flush=True)
        subprocess.run(["java","--enable-native-access=ALL-UNNAMED","--sun-misc-unsafe-memory-access=allow",
            "-XX:ActiveProcessorCount=4","-Xmx3200m","-cp",cp,"org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
            "-no-reflect","-no-stdlib","-jvm-target","25","-opt-in=org.jetbrains.kotlin.ir.symbols.UnsafeDuringIrConstructionAPI",
            "-opt-in=org.jetbrains.kotlin.DeprecatedCompilerApi","-cp",cp,"-d",str(classes),*sources],cwd=checkout,check=True)
        subprocess.run(["jar","cf",str(lib/"gokotlin-compiler.jar"),"-C",str(classes),"."],check=True)
    return sdk
