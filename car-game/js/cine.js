// The camera's finish for strong machines: contact shade in corners, reflections on wet streets and shop floors, sun shafts,
// soft focus, colour. One half-size pass and one full pass, both from the depth of the picture itself.
import * as T from '../vendor/three.bundle.js';
const VS = 'varying vec2 v; void main(){ v=uv; gl_Position=vec4(position.xy,0.,1.); }';
const GL = `varying vec2 v; uniform sampler2D tDepth; uniform mat4 uInvP,uProj,uInvV; uniform vec2 uRes; uniform float uT;
  float dz(vec2 u){ return texture2D(tDepth,u).x; } vec3 at(vec2 u,float d){ vec4 p=uInvP*vec4(vec3(u,d)*2.-1.,1.); return p.xyz/p.w; } vec3 at(vec2 u){ return at(u,dz(u)); }
  float ign(vec2 p){ return fract(52.9829189*fract(dot(p,vec2(.06711056,.00583715)))); }
  vec3 nrm(vec2 u,vec3 P){ vec2 e=1./uRes; vec3 a=at(u+vec2(e.x,0.))-P,b=P-at(u-vec2(e.x,0.)),c=at(u+vec2(0.,e.y))-P,d=P-at(u-vec2(0.,e.y)); vec3 h=abs(a.z)<abs(b.z)?a:b,w=abs(c.z)<abs(d.z)?c:d; return normalize(cross(h,w)); }`;
const mat = (u, f) => new T.ShaderMaterial({ uniforms: u, vertexShader: VS, fragmentShader: GL + f, depthTest: false, depthWrite: false, toneMapped: false });
export class Cine {
  constructor(camera) {
    this.camera = camera; this.enabled = true; this.needsSwap = true; this.clear = false; this.renderToScreen = false;
    const U = this.U = { tDepth: { value: null }, uInvP: { value: new T.Matrix4() }, uProj: { value: new T.Matrix4() }, uInvV: { value: new T.Matrix4() }, uRes: { value: new T.Vector2(1, 1) }, uT: { value: 0 }, uSun: { value: new T.Vector3() }, tDiffuse: { value: null }, tAo: { value: null }, uSunC: { value: new T.Color() }, uWet: { value: 0 }, uRoom: { value: 0 }, uUnder: { value: 0 }, uDof: { value: 0 }, uFocus: { value: 6 }, uNight: { value: 0 } };
    this.half = new T.WebGLRenderTarget(4, 4, { depthBuffer: false }); this.q = new T.Mesh(new T.PlaneGeometry(2, 2)); this.q.frustumCulled = false; this.sc = new T.Scene(); this.sc.add(this.q); this.cam = new T.Camera();
    this.a = mat(U, `uniform vec3 uSun; void main(){ float d=dz(v),ao=1.; if(d<.99999){ vec3 P=at(v,d); if(P.z>-95.){ vec3 N=nrm(v,P); float R=.85,rad=clamp(R*uProj[1][1]*.5/-P.z,.004,.11),asp=uRes.y/uRes.x,o=0.,r0=ign(gl_FragCoord.xy)*6.2832; for(int i=0;i<11;i++){ float fi=float(i),a=r0+fi*2.39996,r=(fi+.6)/11.; vec2 u=v+vec2(cos(a)*asp,sin(a))*rad*r; vec3 D=at(u)-P; float l=length(D)+1e-4; o+=max(0.,dot(N,D)/l-.14-.004*-P.z/9.)*smoothstep(R*1.7,R*.2,l); } ao=mix(clamp(1.-o/11.*2.3,0.,1.),1.,smoothstep(55.,95.,-P.z)); } }
      float ray=0.; if(uSun.z>.01){ vec2 s=(uSun.xy-v)/16.; float j=ign(gl_FragCoord.xy+7.); for(int i=0;i<16;i++){ vec2 u=v+s*(float(i)+j)*.92; if(u.x>0.&&u.y>0.&&u.x<1.&&u.y<1.) ray+=step(.99999,dz(u))*(1.-float(i)/22.); } ray/=16.; float far=length((v-uSun.xy)*vec2(uRes.x/uRes.y,1.)); ray*=smoothstep(1.15,.0,far)*uSun.z; }
      gl_FragColor=vec4(ao,ray,0.,1.); }`);
    this.b = mat(U, `uniform sampler2D tDiffuse,tAo; uniform vec3 uSunC; uniform float uWet,uRoom,uUnder,uDof,uFocus,uNight;
      vec4 mirror(vec3 P,vec3 N){ vec3 D=reflect(normalize(P),N); if(D.z>.35) return vec4(0.); float t=.25+ign(gl_FragCoord.xy)*.25; for(int i=0;i<26;i++){ vec3 S=P+D*t; vec4 c=uProj*vec4(S,1.); vec2 u=c.xy/c.w*.5+.5; if(u.x<0.||u.x>1.||u.y<0.||u.y>1.||c.w<.1) return vec4(0.); float z=at(u).z,gap=z-S.z; if(gap>.04&&gap<.35+t*.16){ vec2 e=smoothstep(vec2(0.),vec2(.09),u)*smoothstep(vec2(1.),vec2(.91),u); return vec4(min(texture2D(tDiffuse,u).rgb,vec3(3.)),e.x*e.y*step(dz(u),.99999)); } t*=1.17; t+=.06; } return vec4(0.); }
      void main(){ vec2 u=v; if(uUnder>.5){ u+=vec2(sin(v.y*19.+uT*1.7),cos(v.x*15.+uT*1.3))*.0042; u=clamp(u,.002,.998); }
        vec3 c=texture2D(tDiffuse,u).rgb; float d=dz(u); vec2 h=2./uRes; float z0=at(u,d).z,ao=0.,ray=0.,w=0.; for(int i=0;i<9;i++){ vec2 o=vec2(float(i-(i/3)*3)-1.,float(i/3)-1.)*h*1.1; vec4 s=texture2D(tAo,u+o); float k=1./(1.+abs(at(u+o).z-z0)*6.); ao+=s.r*k; ray+=s.g; w+=k; } ao/=w; ray/=9.;
        float lum=dot(c,vec3(.2126,.7152,.0722)); if(d<.99999){ c*=mix(ao,1.,smoothstep(.7,2.4,lum)*.5);
          if(uWet+uRoom>.05&&z0>-85.){ vec3 P=at(u,d),N=nrm(u,P),Nw=mat3(uInvV)*N,W=(uInvV*vec4(P,1.)).xyz; float flat_=smoothstep(.95,.985,Nw.y),low=uRoom>.5?1.:smoothstep(.3,.18,W.y)*step(-.5,W.y); if(flat_*low>.01){ float n=sin(W.x*7.3+sin(W.z*5.1)*2.)*sin(W.z*8.7+W.x*2.3); vec3 M=normalize(N+(uRoom>.5?.004:.018)*vec3(n,0.,n*.6)); float f=pow(1.-clamp(dot(normalize(-P),N),0.,1.),uRoom>.5?2.2:2.6); vec4 r=mirror(P,M); c=mix(c,r.rgb,r.a*flat_*low*clamp((uRoom>.5?.1+.45*f:uWet*(.1+.75*f)),0.,.7)*smoothstep(85.,50.,-z0)); } } }
        if(uDof>.01){ float zz=d>=.99999?400.:-z0,b=clamp(abs(zz-uFocus)/max(uFocus,zz)-.22,0.,1.)*uDof; if(b>.02){ vec3 s=c; float k=1.,r0=ign(gl_FragCoord.xy)*6.28; for(int i=0;i<18;i++){ float fi=float(i),a=r0+fi*2.39996,r=sqrt((fi+.5)/18.)*b*.011; vec2 q=u+vec2(cos(a)*uRes.y/uRes.x,sin(a))*r; float dq=-at(q).z,g=dq<uFocus*1.15&&zz>uFocus?.05:1.; s+=min(texture2D(tDiffuse,q).rgb,vec3(6.))*g; k+=g; } c=s/k; } }
        c+=uSunC*ray*(1.-uRoom); float l2=dot(c,vec3(.2126,.7152,.0722)); c=mix(vec3(l2),c,1.07-.1*uNight); c*=mix(vec3(.985,1.,1.03),vec3(1.025,1.,.975),smoothstep(.04,.7,l2)); vec2 q=v-.5; c*=1.-dot(q,q)*.38; c+=(ign(gl_FragCoord.xy+fract(uT)*61.)-.5)*.006*(.3+l2); gl_FragColor=vec4(max(c,0.),1.); }`);
  }
  setSize(w, h) { this.U.uRes.value.set(w, h); this.half.setSize(Math.max(2, w >> 1), Math.max(2, h >> 1)); }
  /** sun: direction to it; s: { sun colour, clear 0..1, wet, room, under, dof, focus, night, t } */
  set(sun, s) { const U = this.U, c = this.camera, p = this.p ??= new T.Vector3(); p.copy(sun).multiplyScalar(1000).add(c.position).project(c); const front = p.z < 1 && sun.y > -.02 && !s.room && !s.under, off = Math.max(Math.abs(p.x), Math.abs(p.y)); U.uSun.value.set(p.x * .5 + .5, p.y * .5 + .5, front ? Math.max(0, 1 - Math.max(0, off - 1) / .5) * s.clear * (1 - s.night) : 0); U.uSunC.value.copy(s.col).multiplyScalar(.42); U.uWet.value = s.wet; U.uRoom.value = s.room ? 1 : 0; U.uUnder.value = s.under ? 1 : 0; U.uDof.value = s.dof; U.uFocus.value = s.focus; U.uNight.value = s.night; U.uT.value = s.t % 600; }
  render(r, out, src) {
    const U = this.U, c = this.camera, auto = r.autoClear; U.tDepth.value = src.depthTexture; U.uInvP.value.copy(c.projectionMatrixInverse); U.uProj.value.copy(c.projectionMatrix); U.uInvV.value.copy(c.matrixWorld); r.autoClear = false;
    this.q.material = this.a; U.tAo.value = null; U.tDiffuse.value = null; r.setRenderTarget(this.half); r.render(this.sc, this.cam); this.q.material = this.b; U.tAo.value = this.half.texture; U.tDiffuse.value = src.texture; r.setRenderTarget(this.renderToScreen ? null : out); r.render(this.sc, this.cam); r.autoClear = auto;
  }
  dispose() { this.half.dispose(); this.a.dispose(); this.b.dispose(); this.q.geometry.dispose(); }
}
