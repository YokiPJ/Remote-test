import test from 'node:test';import assert from 'node:assert/strict';import {parseInstrumentation,parseBattery,report,batterySafe,shouldFallback,lockedEvidence} from '../scripts/results.mjs';
test('instrumentation JSON and typed counters',()=>{let p=parseInstrumentation('INSTRUMENTATION_RESULT: sample_frames=30\nINSTRUMENTATION_RESULT: sample_ms=1000\nINSTRUMENTATION_RESULT: gameplay="{\\"rounds\\":2}"\nINSTRUMENTATION_CODE: -1\n');assert.equal(p.ok,true);assert.equal(p.result.gameplay.rounds,2);assert.equal(p.result.sample_frames,30);});
test('errors and missing results do not pass',()=>{assert.equal(parseInstrumentation('').ok,false);assert.equal(parseInstrumentation('INSTRUMENTATION_RESULT: cleanup_codec=bad\nINSTRUMENTATION_CODE: -1').ok,false);});
test('battery data and report exclude device ID',()=>{let b=parseBattery('  temperature: 362\n  status: 3\n  health: 2\n  level: 61\n  AC powered: false\n  USB powered: false\n  Wireless powered: false\n  present: true');assert.equal(b.temperatureC,36.2);assert.equal(b.charging,false);let r=report({raw:'INSTRUMENTATION_RESULT: display_id=90\nINSTRUMENTATION_RESULT: encoded_frames=30\nINSTRUMENTATION_RESULT: sample_frames=30\nINSTRUMENTATION_RESULT: sample_ms=1000\nINSTRUMENTATION_CODE: -1',client:{received:30,decoded:30,latencies:[90,100]}});assert.equal(r.encodedFpsMean,30);assert.equal(r.latencyCanvasMs.median,95);assert.equal(r.details.display_id,undefined);});

test('battery guard fails closed on missing or inconsistent telemetry',()=>{
 const base='temperature: 337\nstatus: 3\nhealth: 2\nlevel: 56\nAC powered: false\nUSB powered: false\nWireless powered: false\npresent: true';
 assert.equal(batterySafe(parseBattery(base)),true);
 for(const line of base.split('\n'))assert.equal(batterySafe(parseBattery(base.replace(line,''))),false,line);
 for(const [a,b] of [['337','395'],['337','-1'],['56','101'],['56','24'],['status: 3','status: 1'],['AC powered: false','AC powered: true'],['present: true','present: false']])assert.equal(batterySafe(parseBattery(base.replace(a,b))),false,b);
});
test('fallback requires opt-in, safe cleanup and expected injected failure',()=>{
 const r={ok:false,stopped:null,details:{cleanup:'released',fallback_available:true},failureKeys:['error'],expectedFailurePassed:true};
 assert.equal(shouldFallback(r,{enabled:true,inject:true}),true);
 assert.equal(shouldFallback(r,{enabled:true}),true);
 assert.equal(shouldFallback(r,{inject:true}),false);
 assert.equal(shouldFallback({...r,stopped:'battery_guard'},{enabled:true}),false);
 assert.equal(shouldFallback({...r,expectedFailurePassed:false},{enabled:true,inject:true}),false);
 assert.equal(shouldFallback({...r,failureKeys:['cleanup_codec']},{enabled:true}),false);
 assert.equal(shouldFallback({...r,ok:true},{enabled:true}),false);
});

test('locked evidence requires nonzero, complete matching samples',()=>{
 assert.equal(lockedEvidence({power_samples:3,locked_samples:3,noninteractive_samples:3}),true);
 for(const x of [{},{power_samples:0,locked_samples:0,noninteractive_samples:0},{power_samples:3,locked_samples:2,noninteractive_samples:3},{power_samples:3,locked_samples:3},{power_samples:1,locked_samples:1,noninteractive_samples:1}])assert.equal(lockedEvidence(x),false);
});
