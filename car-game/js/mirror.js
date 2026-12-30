// Planar reflection: the street seen from under the asphalt, drawn into a small picture that wet ground looks up by screen position.
import * as T from '../vendor/three.bundle.js';
export const mirU = { tRefl: { value: new T.Texture() }, uTM: { value: new T.Matrix4() }, uRefl: { value: 0 }, uSdr: { value: 0 } };
/** things on layer 1 show up in puddles; phones draw only layer 2, the big and bright things */
export const reflect = (o, minor) => { o.traverse(q => { q.layers.enable(1); if (!minor) q.layers.enable(2); }); return o; };
const v = new T.Vector3(), f = new T.Vector3(), u = new T.Vector3();
export class Mirror {
  constructor() { this.cam = new T.PerspectiveCamera(); this.cam.layers.set(1); this.k = 0; this.plain(false); }
  /** plain: the picture is made with the very shaders of the screen (tone curve and all), so a phone never compiles or looks up a second set */
  plain(on) { this.rt?.dispose(); const t = this.rt = new T.WebGLRenderTarget(8, 8, { type: on ? T.UnsignedByteType : T.HalfFloatType, generateMipmaps: true, minFilter: T.LinearMipmapLinearFilter }); if (on) { t.isXRRenderTarget = true; t.texture.colorSpace = T.SRGBColorSpace; t.texture.internalFormat = 'RGBA8'; } this.cam.layers.set(on ? 2 : 1); mirU.uSdr.value = on ? 1 : 0; mirU.tRefl.value = t.texture; }
  size(w, h) { this.rt.setSize(Math.max(8, Math.round(w)), Math.max(8, Math.round(h))); this.k = 0; }
  /** every: draw one frame in this many; the look-up matrix is kept from the frame that was drawn, so it never slides */
  draw(r, scene, camera, on, every) {
    mirU.uRefl.value = on ? 1 : 0; if (!on) { this.k = 0; return; } const c = this.cam, E = camera.matrixWorld.elements, L = this.was ??= [0, 0, 0, 0, 0, 0], cut = Math.abs(E[12] - L[0]) + Math.abs(E[13] - L[1]) + Math.abs(E[14] - L[2]) > 1.6 || E[8] * L[3] + E[9] * L[4] + E[10] * L[5] < .9992; if (this.k++ % every && !cut) return; for (let i = 0; i < 3; i++) { L[i] = E[12 + i]; L[i + 3] = E[8 + i]; }
    c.position.setFromMatrixPosition(camera.matrixWorld); f.set(0, 0, -1).transformDirection(camera.matrixWorld); u.set(0, 1, 0).transformDirection(camera.matrixWorld); if (c.position.y < .1) { mirU.uRefl.value = 0; return; }
    c.position.y *= -1; v.set(c.position.x + f.x, c.position.y - f.y, c.position.z + f.z); c.up.set(u.x, -u.y, u.z); c.lookAt(v); c.projectionMatrix.copy(camera.projectionMatrix); c.projectionMatrixInverse.copy(camera.projectionMatrixInverse); c.updateMatrixWorld();
    mirU.uTM.value.set(.5, 0, 0, .5, 0, .5, 0, .5, 0, 0, .5, .5, 0, 0, 0, 1).multiply(c.projectionMatrix).multiply(c.matrixWorldInverse);
    const sh = r.shadowMap.autoUpdate, nu = r.shadowMap.needsUpdate, t = r.getRenderTarget(); r.shadowMap.autoUpdate = false; r.shadowMap.needsUpdate = false; r.setRenderTarget(this.rt); r.clear(); r.render(scene, c); r.setRenderTarget(t); r.shadowMap.autoUpdate = sh; r.shadowMap.needsUpdate = nu;
  }
}
/** shader lines for ground that can be wet: `pudd` is 0 on damp tarmac and 1 in a puddle */
export const REFL = {
  vars: 'varying vec4 vRf;', vert: '\n vRf=uTM*modelMatrix*vec4(position,1.);',
  frag: `if(uRefl>.5&&uWet>.02){ vec2 q=vRf.xy/vRf.w; float nr=clamp(9./vRf.w,.12,1.); vec3 dn=normal-nonPerturbedNormal; vec2 off=dn.xy*mix(.075,.012,pudd)*nr; if(uSdr>.5) off*=.5; off.y+=uRain*pudd*.004*sin(vRf.x*9.+uTime*13.); float sp=mix(.05,.0035,pudd)*(.35+.65*nr),lod=mix(3.2,.4,pudd); vec3 c=vec3(0.);
    for(int i=0;i<REFL_N;i++){ float a=(float(i)+fract(52.98*fract(dot(gl_FragCoord.xy,vec2(.0671,.00584)))))/float(REFL_N)-.35; vec3 e=textureLod(tRefl,clamp(q+off+vec2(0.,a*sp),.002,.998),lod).rgb; if(uSdr>.5) e=e*e*.55/(1.25-min(e,1.)); c+=min(e,vec3(9.)); } c/=float(REFL_N);
    float cs=clamp(dot(normal,normalize(vViewPosition)),0.,1.),fr=pow(1.-cs,2.4),k=REFL_K*uWet*mix(.2+.6*fr,.34+.62*fr,pudd); k=min(k,.72); reflectedLight.indirectSpecular=reflectedLight.indirectSpecular*(1.-min(1.,k*1.6))+c*k; reflectedLight.directDiffuse*=1.-k*.8; reflectedLight.indirectDiffuse*=1.-k*.8; }`
};
