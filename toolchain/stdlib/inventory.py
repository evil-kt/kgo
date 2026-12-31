"""Read public common Kotlin declarations from a local sources jar and compare the Go stubs."""
from pathlib import Path
import argparse, hashlib, json, os, subprocess, sys
from coverage import audit

here=Path(__file__).resolve().parent
kg=here.parents[1]
p=argparse.ArgumentParser()
p.add_argument("sources",type=Path)
p.add_argument("--lib",type=Path,default=kg/"build/frontend/engines/2.5.0/jvm/lib")
p.add_argument("--out",type=Path,default=kg/"build/stdlib")
p.add_argument("--compile-calls", action="store_true", help="Also compile representative K2 2.5.0 call sites on JVM and Go")
p.add_argument("--execute-types", action="store_true", help="Check Kotlin class literals, typeOf and runtime membership")
p.add_argument("--execute-defaults", action="store_true", help="Compare calls that omit one or all default arguments")
p.add_argument("--execute-calls", action="store_true", help="Run deterministic common API examples and compare results")
p.add_argument("--race", action="store_true", help="Build executable samples with Go race detection")
p.add_argument("--batch-size", type=int, default=400)
p.add_argument("--jobs", type=int, default=1)
p.add_argument("--timeout", type=int, default=420, help="Seconds per command in a call batch")
p.add_argument("--vet", action="store_true", help="Include go vet for every call batch")
opts=p.parse_args()
if min(opts.batch_size, opts.jobs, opts.timeout) < 1:
    p.error("Use positive values for jobs, batch size and timeout.")
if opts.vet and not (opts.compile_calls or opts.execute_calls or opts.execute_defaults or opts.execute_types):
    p.error("--vet needs a call or type check.")
if opts.race and not (opts.execute_calls or opts.execute_defaults or opts.execute_types):
    p.error("--race needs --execute-calls, --execute-defaults or --execute-types.")
if not opts.sources.is_file():
    p.error(f"Missing source archive {opts.sources}")
if not list(opts.lib.glob("kotlin-compiler-embeddable-*.jar")):
    p.error(f"Missing compiler in {opts.lib}. Bootstrap Kotlin 2.5.0 or supply --lib.")
opts.out.mkdir(parents=True,exist_ok=True)
src=here/'Inventory.kt'
lib=[j for j in sorted(opts.lib.glob('*.jar')) if j.name not in {"gokotlin-compiler.jar", "kmr-k2.jar"}]
cp=os.pathsep.join(str(j) for j in lib)
jvm=['java','--enable-native-access=ALL-UNNAMED','--sun-misc-unsafe-memory-access=allow','-Xmx1800m','-XX:ActiveProcessorCount=3']
scanner=opts.out/'scanner.jar'
if not scanner.exists() or scanner.stat().st_mtime<max([src.stat().st_mtime]+[j.stat().st_mtime for j in lib]):
    subprocess.run(jvm+['-cp',cp,'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-reflect','-no-stdlib',
                        '-opt-in=org.jetbrains.kotlin.CoreEnvironmentDeprecation', '-opt-in=org.jetbrains.kotlin.config.MessageCollectorAccess',
                        '-opt-in=org.jetbrains.kotlin.config.CompilerConfiguration.Internals','-cp',cp,'-d',str(scanner),str(src)],check=True)
with (opts.out/'declarations.tsv').open('w') as out:
    subprocess.run(jvm+['-cp',str(scanner)+os.pathsep+cp,'InventoryKt',str(opts.sources),str(kg/'stdlib')],stdout=out,check=True)

audit(opts.out)
(opts.out / "origin.json").write_text(json.dumps({
    "sources": opts.sources.name,
    "sha256": hashlib.sha256(opts.sources.read_bytes()).hexdigest(),
    "compiler": next(opts.lib.glob("kotlin-compiler-embeddable-*.jar")).name,
    "scope": "commonMain public declarations, including platform-specific annotations",
    "method": "PSI declaration shapes. Protected Go overrides are excluded from public matches. See review.tsv for unmatched forms and details.tsv for differences within shape matches."
}, indent=2) + "\n")

if opts.compile_calls or opts.execute_calls or opts.execute_defaults or opts.execute_types:
    sys.path.insert(0, str(kg / "toolchain/tests"))
    from build_inputs import BuildInputs
    if "KGO_ENGINE" not in os.environ:
        p.error("Run these checks via ./kgo inventory from a bootstrapped checkout.")
    opts.build = BuildInputs.read(kg, os.environ)

if opts.compile_calls:
    from call_check import run
    run(opts)

if opts.execute_calls or opts.execute_defaults:
    from sample_check import run as run_samples
    if opts.execute_calls:
        run_samples(opts)
    if opts.execute_defaults:
        run_samples(opts, defaults=True)

if opts.execute_types:
    from type_check import run as run_types
    run_types(opts)
