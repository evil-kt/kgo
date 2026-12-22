// Optional independent syntax check. Requires Ajv 8 with Draft 2020-12 support.
const fs = require("node:fs"), path = require("node:path");
const Ajv = require("ajv/dist/2020").default;
const root = path.resolve(__dirname, "..");
const data = name => JSON.parse(fs.readFileSync(path.join(root, name), "utf8"));
const ajv = new Ajv({ strict: true });
const schemas = Object.fromEntries(["fragment","link","policy"].map(name =>
  [name, ajv.compile(data("schema/"+name+".schema.json"))]));
let valid = 0, invalid = 0;
for (const file of fs.readdirSync(path.join(root,"examples")).sort()) {
  if (!file.endsWith(".json")) continue;
  const which = file.endsWith(".link.json") ? "link" : file.endsWith(".policy.json") ? "policy" : "fragment";
  const value = data("examples/"+file), check = schemas[which];
  if (!check(value)) throw Error(file+" "+ajv.errorsText(check.errors));
  valid++;
  for (const bad of [{...value, major:2}, {...value, unsupported:true},
                     {...value, format:which=="link"?"kotlin-go.kmd":"kotlin-go.kmd.link"}]) {
    if (check(bad)) throw Error("accepted invalid input: "+file);
    invalid++;
  }
}
console.log("Ajv "+require("ajv/package.json").version+" passed "+valid+
            " valid and "+invalid+" invalid schema examples");
