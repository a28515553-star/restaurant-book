// Scratches, rust and dust: one tile of wear laid over car paint and iron from three sides, with its own roughness and relief.
import * as T from '../vendor/three.bundle.js';
import A from './assets.js';
import { air } from './weather.js';
const none = new T.Texture();
export const wearU = { tWear: { value: none }, tWearN: { value: none }, tRust: { value: none } };
export function wearReady() { wearU.tWear.value = A.tex.wear; wearU.tWearN.value = A.tex.wear_n; wearU.tRust.value = A.tex.rust_c; }
/** kind 'paint' reads aWear (instances) or uWear (one car); 'iron' rusts from the foot up. fine: with relief */
export function worn(m, kind) {
  const own = m.userData.wear = { value: .15 }, old = m.onBeforeCompile;
  m.onBeforeCompile = (s, r) => {
    old?.call(m, s, r); Object.assign(s.uniforms, wearU, { uWear: own, uWet: air.uWet }); const fine = !m.userData.plain, iron = kind === 'iron';
    s.vertexShader = s.vertexShader.replace('#include <common>', `#include <common>\nvarying vec3 vWp,vWn; varying float vWr; uniform float uWear;\n${iron ? '' : '#ifdef USE_INSTANCING\nattribute float aWear;\n#endif'}`).replace('#include <begin_vertex>', `#include <begin_vertex>\n vWp=position; vWn=normal; vWr=uWear;\n #ifdef USE_INSTANCING\n ${iron ? 'vWr=fract(instanceMatrix[3].x*.37+instanceMatrix[3].z*.71)*.4+.08; vWp.xz+=fract(instanceMatrix[3].xz*.31)*3.;' : 'vWr=aWear; vWp.z+=aWear*7.3;'}\n #endif`);
    s.fragmentShader = s.fragmentShader.replace('#include <common>', '#include <common>\nvarying vec3 vWp,vWn; varying float vWr; uniform sampler2D tWear,tWearN,tRust; uniform float uWet; float wRust=0.,wSc=0.,wDu=0.; vec2 wUv;')
      .replace('#include <color_fragment>', `#include <color_fragment>\n { vec3 a=abs(vWn); wUv=(a.y>.62?vWp.xz:a.x>a.z?vWp.zy:vWp.xy)*${iron ? '.55' : '.42'}; vec3 w=texture2D(tWear,wUv).rgb; float low=smoothstep(${iron ? '1.6,.0' : '.62,.22'},vWp.y);
        float rr=${iron ? 'vWr*.5' : 'max(0.,vWr-.24)*.62'}; rr+=low*.6*rr; wRust=smoothstep(.98-rr,1.03-rr,w.g); wSc=w.r*smoothstep(.02,.5,vWr)*(1.-wRust); wDu=clamp((w.b*.9-.22+low*.45+max(vWn.y,0.)*.12)*(.25+vWr),0.,.62)*(1.-uWet*.75);
        diffuseColor.rgb=mix(diffuseColor.rgb,${iron ? 'vec3(.32)' : 'mix(vec3(.62),diffuseColor.rgb*1.6+.12,.4)'},wSc*.75); diffuseColor.rgb=mix(diffuseColor.rgb,texture2D(tRust,wUv*2.3).rgb*(.55+.75*w.b),wRust*.94); diffuseColor.rgb=mix(diffuseColor.rgb,vec3(.42,.34,.25),wDu*(1.-wRust*.6)); }`)
      .replace('#include <roughnessmap_fragment>', '#include <roughnessmap_fragment>\n roughnessFactor=mix(mix(roughnessFactor,.55,wSc),.93,max(wRust,wDu)); roughnessFactor*=1.-uWet*.35;')
      .replace('#include <metalnessmap_fragment>', '#include <metalnessmap_fragment>\n metalnessFactor=mix(mix(metalnessFactor,.8,wSc*.6),.04,max(wRust,wDu));')
      .replace('#include <clearcoat_normal_fragment_begin>', `${fine ? '{ vec3 t=texture2D(tWearN,wUv).xyz*2.-1.; vec3 e1=normalize(dFdx(vViewPosition)*dFdy(wUv.y)-dFdy(vViewPosition)*dFdx(wUv.y)+1e-7),e2=normalize(cross(normal,e1)); normal=normalize(normal+(e1*t.x+e2*t.y)*(wRust*.9+wSc*1.1)); }' : ''}\n#include <clearcoat_normal_fragment_begin>`)
      .replace('#include <lights_physical_fragment>', '#include <lights_physical_fragment>\n #ifdef USE_CLEARCOAT\n material.clearcoat*=1.-max(max(wRust,wDu*1.4),wSc*.5);\n #endif');
  }; const key = m.customProgramCacheKey?.bind(m); m.customProgramCacheKey = () => 'wear' + kind + !!m.userData.plain + key(); return m;
}
