// Light you can see. Beams: real cones of lit air, worked out along the line of sight inside each cone (fog, dust, rain, night haze).
// Halos: soft glows on lamps, signs and headlights, for machines that have no full bloom pass.
import * as T from '../vendor/three.bundle.js';
const q = new T.Quaternion(), Z = new T.Vector3(0, 0, 1), d = new T.Vector3(), p = new T.Vector3(), s = new T.Vector3(), M = new T.Matrix4();
const VS = `attribute vec4 aCol; varying vec3 vO,vP; varying vec4 vC; varying vec2 vY; varying vec3 vW; void main(){ mat4 m=modelMatrix*instanceMatrix; mat4 inv=inverse(m); vec4 w=m*vec4(position,1.); vO=(inv*vec4(cameraPosition,1.)).xyz; vP=position; vC=aCol; vY=vec2(cameraPosition.y,w.y); vW=w.xyz; gl_Position=projectionMatrix*viewMatrix*w; }`;
const FS = `varying vec3 vO,vP; varying vec4 vC; varying vec2 vY; varying vec3 vW; uniform float uT,uDust;
  float h(vec3 p){ p=fract(p*.3183+.1); p*=17.; return fract(p.x*p.y*p.z*(p.x+p.y+p.z)); } float n(vec3 x){ vec3 i=floor(x),f=fract(x); f=f*f*(3.-2.*f); return mix(mix(mix(h(i),h(i+vec3(1,0,0)),f.x),mix(h(i+vec3(0,1,0)),h(i+vec3(1,1,0)),f.x),f.y),mix(mix(h(i+vec3(0,0,1)),h(i+vec3(1,0,1)),f.x),mix(h(i+vec3(0,1,1)),h(i+vec3(1,1,1)),f.x),f.y),f.z); }
  void main(){ vec3 D=vP-vO; float a=dot(D.xy,D.xy)-D.z*D.z,b=dot(vO.xy,D.xy)-vO.z*D.z,c=dot(vO.xy,vO.xy)-vO.z*vO.z,q=b*b-a*c; if(q<0.) discard; q=sqrt(q); float t0=(-b-q)/a,t1=(-b+q)/a; if(t0>t1){ float x=t0; t0=t1; t1=x; }
    float zA=-vO.z/D.z,zB=(1.-vO.z)/D.z,lo=min(zA,zB),hi=max(zA,zB); if(a>0.){ t0=max(t0,lo); t1=min(t1,hi); } else { if(D.z>0.){ t0=max(t1,0.); t1=hi; } else { t1=t0; t0=max(zB,0.); if(vO.z<1.) t0=0.; } }
    t0=max(t0,0.); if(vY.y<vY.x) t1=min(t1,vY.x/(vY.x-vY.y)); if(t1<=t0) discard;
    float st=(t1-t0)/float(STEPS),j=fract(52.98*fract(dot(gl_FragCoord.xy,vec2(.0671,.00584)))),sum=0.; vec3 dw=vW-cameraPosition; for(int i=0;i<STEPS;i++){ float t=t0+st*(float(i)+j); vec3 P=vO+D*t; float r=length(P.xy)/max(P.z,.001),e=smoothstep(1.,.15,r); float f=e*e*(1.-P.z)*(1.-P.z)/(.1+P.z*.7+P.z*P.z*2.2); vec3 w=cameraPosition+dw*t; f*=mix(1.,.35+1.3*n(w*vec3(.55,.8,.55)+vec3(uT*.45,-uT*.08,uT*.2)),uDust); sum+=f; }
    sum*=st*length(dw)*vC.a; sum=1.-exp(-sum); gl_FragColor=vec4(vC.rgb*sum,1.);
    #include <tonemapping_fragment>
    #include <colorspace_fragment>
  }`;
export class Glow {
  constructor(scene, cheap) {
    const n = this.max = cheap ? 26 : 72, g = new T.CylinderGeometry(1, .012, 1, cheap ? 14 : 24, 1).translate(0, .5, 0).rotateX(Math.PI / 2); this.U = { uT: { value: 0 }, uDust: { value: .5 } };
    const mk = (max, side, test) => { const G = g.clone(), c = new T.InstancedBufferAttribute(new Float32Array(max * 4), 4); G.setAttribute('aCol', c); const m = new T.InstancedMesh(G, new T.ShaderMaterial({ uniforms: this.U, vertexShader: VS, fragmentShader: FS, defines: { STEPS: cheap ? 5 : 9 }, transparent: true, blending: T.AdditiveBlending, depthWrite: false, depthTest: test, side, fog: false }), max); m.frustumCulled = false; m.renderOrder = 6; m.count = 0; m.visible = false; scene.add(m); return { m, c, n: 0, max }; };
    this.out = mk(n, T.FrontSide, true); this.in = mk(2, T.BackSide, false); // the helicopter's beam is often seen from inside
    const N = this.hm = cheap ? 90 : 170, H = new T.InstancedBufferGeometry(); H.setAttribute('position', new T.Float32BufferAttribute([-1, -1, 0, 1, -1, 0, 1, 1, 0, -1, 1, 0], 3)); H.setIndex([0, 1, 2, 0, 2, 3]); this.hp = new T.InstancedBufferAttribute(new Float32Array(N * 4), 4); this.hc = new T.InstancedBufferAttribute(new Float32Array(N * 4), 4); H.setAttribute('aP', this.hp); H.setAttribute('aC', this.hc);
    this.h = new T.Mesh(H, new T.ShaderMaterial({ transparent: true, blending: T.AdditiveBlending, depthWrite: false, fog: false, uniforms: {}, vertexShader: 'attribute vec4 aP,aC; varying vec2 v; varying vec4 c; void main(){ v=position.xy; c=aC; vec4 p=viewMatrix*vec4(aP.xyz,1.); p.xy+=position.xy*vec2(aP.w*aC.a,aP.w); p.z+=min(.35+aP.w*.3,-p.z*.5); gl_Position=projectionMatrix*p; }', fragmentShader: 'varying vec2 v; varying vec4 c; void main(){ float r=length(v),g=max(0.,1.-r); gl_FragColor=vec4(c.rgb*(g*g*g*.55+pow(g,9.)*.9),1.);\n #include <tonemapping_fragment>\n #include <colorspace_fragment>\n }' })); this.h.frustumCulled = false; this.h.renderOrder = 7; this.h.visible = false; this.h.layers.enable(1); this.h.layers.enable(2); scene.add(this.h); this.k = 0;
  }
  start() { this.out.n = this.in.n = this.k = 0; }
  /** a cone of light from (x,y,z) towards (dx,dy,dz), L metres long, w = half width at its end */
  beam(x, y, z, dx, dy, dz, L, w, r, g, b, k, inside) { const B = inside ? this.in : this.out; if (B.n >= B.max || k < .002) return; q.setFromUnitVectors(Z, d.set(dx, dy, dz).normalize()); M.compose(p.set(x, y, z), q, s.set(w, w, L)); B.m.setMatrixAt(B.n, M); B.c.setXYZW(B.n++, r, g, b, k); }
  halo(x, y, z, size, r, g, b, wide = 1) { if (this.k >= this.hm) return; this.hp.setXYZW(this.k, x, y, z, size); this.hc.setXYZW(this.k++, r, g, b, wide); }
  end(t, dust) { this.U.uT.value = t; this.U.uDust.value = dust; for (const B of [this.out, this.in]) { B.m.count = B.n; B.m.visible = B.n > 0; if (B.n) { B.m.instanceMatrix.needsUpdate = B.c.needsUpdate = true; } } this.h.geometry.instanceCount = this.k; this.h.visible = this.k > 0; if (this.k) this.hp.needsUpdate = this.hc.needsUpdate = true; }
}
