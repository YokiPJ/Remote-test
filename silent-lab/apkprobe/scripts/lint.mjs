import fs from 'node:fs';import path from 'node:path';import {spawnSync} from 'node:child_process';
const root=path.resolve(new URL('..',import.meta.url).pathname);
const repo=path.resolve(root,'../..');const fail=m=>{throw Error(m);};
const required=['AndroidManifest.xml','build.sh','package-lock.json','assets/lab-config.json','assets/game/index.html','assets/game/game.js','assets/game/lab-simulation.js','assets/avc-viewer.html','assets/player.js'];
for(const f of required)if(!fs.existsSync(path.join(root,f)))fail('missing '+f);
let manifest=fs.readFileSync(path.join(root,'AndroidManifest.xml'),'utf8');
if(/<uses-permission\b/.test(manifest)||!/android:debuggable="false"/.test(manifest)||!/android:allowBackup="false"/.test(manifest)||!/android:exported="false"/.test(manifest))fail('manifest security invariant');
for(const f of ['assets/game/game.js','assets/game/lab-simulation.js','assets/player.js','scripts/results.mjs','scripts/physical.mjs']){let r=spawnSync(process.execPath,['--check',path.join(root,f)],{encoding:'utf8'});if(r.status!==0)fail(r.stderr);}
for(const f of ['build.sh','scripts/test-fast.sh']){let r=spawnSync('bash',['-n',path.join(root,f)],{encoding:'utf8'});if(r.status!==0)fail(r.stderr);}
for(const f of ['README.md','CONTRIBUTING.md','docs/architecture.md','docs/validation.md','docs/security.md']){
  let file=path.join(repo,f);if(!fs.existsSync(file))fail('missing '+f);
  let s=fs.readFileSync(file,'utf8');if(!s.trim().startsWith('#'))fail('heading missing '+f);
  for(const m of s.matchAll(/\]\(([^)]+)\)/g)){let link=m[1].split('#')[0];if(!link||/^[a-z]+:/i.test(link))continue;if(!fs.existsSync(path.resolve(path.dirname(file),link)))fail('broken local link '+f+' -> '+link);}
}
console.log('LINT_OK');
