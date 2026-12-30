// The film look, inside the tone curve itself, so phones get it at no cost: teal in the shadows, amber in the lights, a soft shoulder, lifted blacks.
import * as T from '../vendor/three.bundle.js';
const C = T.ShaderChunk, a = 'vec3 CustomToneMapping( vec3 color ) { return color; }'; if (!C.tonemapping_pars_fragment.includes(a)) console.warn('film grade not applied');
C.tonemapping_pars_fragment = C.tonemapping_pars_fragment.replace(a, `vec3 CustomToneMapping( vec3 color ) { vec3 c=sqrt(clamp(ACESFilmicToneMapping(color),0.,1.)); float l=dot(c,vec3(.2126,.7152,.0722));
  c*=mix(vec3(.90,1.005,1.09),vec3(1.065,1.0,.915),smoothstep(.12,.78,l)); c=mix(c,c*c*(3.-2.*c),.34); l=dot(c,vec3(.2126,.7152,.0722)); c=mix(vec3(l),c,1.12); c=c*.982+vec3(.010,.016,.022)*(1.-l); return c*c; }`);
