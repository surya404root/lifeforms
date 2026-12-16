package com.lifeforms.exchange.render

object Shaders {
    const val SCENE_VS = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=1) in vec3 aNrm;
layout(location=2) in vec3 aCol;
layout(location=3) in vec4 aMat;
layout(location=4) in vec4 iPosYaw;
layout(location=5) in vec4 iData;
uniform mat4 uVP;
uniform mat4 uLightVP;
uniform float uTime;
uniform int uAnim;
uniform vec3 uWind;
out vec3 vWorld; out vec3 vNrm; out vec3 vCol; out vec4 vMat; out vec4 vLight; out float vFlag; out float vSeed;
void main(){
  vec3 p = aPos; vec3 n = aNrm;
  float s = iData.x;
  if (uAnim == 1) {
    float w = aMat.z; float t = uTime*iData.z + iData.y*6.2831 + aMat.w;
    if (w > 0.0) { p.z += sin(t)*w*0.28; p.y += max(0.0, cos(t))*w*0.14; }
    else if (w < 0.0) { float a = -w; p.y += sin(t)*abs(p.x)*0.55*a; p.x += sin(t*0.8 + p.z*4.0)*0.06*a; }
  } else if (uAnim == 2) {
    float w = aMat.z; w = w*w;
    float ph = iData.y*6.2831 + uTime*1.6 + p.y*0.8;
    p.x += (uWind.x*(0.5+0.5*sin(ph)) + 0.04*sin(uTime*0.9+iData.y*40.0))*w;
    p.z += (uWind.z*(0.5+0.5*sin(ph)))*w;
  }
  float c = cos(iPosYaw.w); float sn = sin(iPosYaw.w);
  vec3 r = vec3(c*p.x + sn*p.z, p.y, -sn*p.x + c*p.z);
  vec3 nn = vec3(c*n.x + sn*n.z, n.y, -sn*n.x + c*n.z);
  vec3 world = iPosYaw.xyz + r*s;
  vWorld = world; vNrm = nn; vCol = aCol; vMat = aMat; vFlag = iData.w; vSeed = iData.y;
  vLight = uLightVP*vec4(world,1.0);
  gl_Position = uVP*vec4(world,1.0);
}"""

    const val DEPTH_FS = """#version 300 es
precision highp float;
void main(){}"""

    const val SCENE_FS = """#version 300 es
precision highp float;
precision highp int;
precision highp sampler2DShadow;
in vec3 vWorld; in vec3 vNrm; in vec3 vCol; in vec4 vMat; in vec4 vLight; in float vFlag; in float vSeed;
uniform vec3 uCam; uniform vec3 uKeyDir; uniform vec3 uKeyCol; uniform vec3 uSkyAmb; uniform vec3 uGndAmb;
uniform vec3 uFogCol; uniform float uFog; uniform float uTime; uniform float uSea; uniform int uTerrain; uniform int uDetail;
uniform int uAnim;
uniform sampler2DShadow uShadow; uniform int uShadowMode; uniform float uTexel; uniform float uExposure;
out vec4 oColor;
float hash21(vec2 p){ p = fract(p*vec2(123.34,456.21)); p += dot(p,p+45.32); return fract(p.x*p.y); }
float vnoise(vec2 p){ vec2 i=floor(p); vec2 f=fract(p); f=f*f*(3.0-2.0*f);
  return mix(mix(hash21(i),hash21(i+vec2(1.0,0.0)),f.x), mix(hash21(i+vec2(0.0,1.0)),hash21(i+vec2(1.0,1.0)),f.x), f.y); }
float shadowAt(vec4 lp, float ndl){
  vec3 pc = lp.xyz/lp.w*0.5+0.5;
  if (pc.z>1.0 || pc.x<0.0 || pc.x>1.0 || pc.y<0.0 || pc.y>1.0) return 1.0;
  float bias = max(0.0025*(1.0-ndl), 0.0007);
  if (uShadowMode==1) return texture(uShadow, vec3(pc.xy, pc.z-bias));
  float sum = 0.0;
  for (int x=-1;x<=1;x++) for (int y=-1;y<=1;y++) sum += texture(uShadow, vec3(pc.xy+vec2(float(x),float(y))*uTexel, pc.z-bias));
  return sum/9.0;
}
void main(){
  vec3 N = normalize(vNrm); vec3 V = normalize(uCam - vWorld); vec3 L = normalize(uKeyDir);
  vec3 albedo = vCol; float rough = clamp(vMat.x,0.06,1.0); float metal = vMat.y;
  if (uTerrain==1) {
    if (uDetail==1) {
      vec2 q = vWorld.xz*7.0; float n1=vnoise(q); float nx=vnoise(q+vec2(0.15,0.0)); float nz=vnoise(q+vec2(0.0,0.15));
      N = normalize(N + vec3(n1-nx, 0.0, n1-nz)*1.4);
      albedo *= 0.88+0.24*vnoise(vWorld.xz*2.3);
    } else { albedo *= 0.92+0.16*vnoise(vWorld.xz*2.3); }
    float wet = 1.0 - smoothstep(uSea, uSea+0.22, vWorld.y);
    albedo *= 1.0-0.35*wet; rough *= 1.0-0.4*wet;
  } else if (uAnim==2) { albedo *= 0.86 + 0.28*fract(vSeed*13.7); }
  float ndl = max(dot(N,L),0.0);
  vec3 H = normalize(V+L); float ndh = max(dot(N,H),0.0); float ndv = max(dot(N,V),0.001);
  float a = rough*rough; float a2 = a*a;
  float dd = ndh*ndh*(a2-1.0)+1.0; float D = a2/(3.14159*dd*dd);
  float k = (rough+1.0)*(rough+1.0)/8.0;
  float G = (ndl/(ndl*(1.0-k)+k))*(ndv/(ndv*(1.0-k)+k));
  vec3 F0 = mix(vec3(0.04), albedo, metal);
  vec3 F = F0 + (1.0-F0)*pow(1.0-max(dot(H,V),0.0),5.0);
  vec3 spec = D*G*F/(4.0*ndl*ndv+0.001);
  vec3 kd = (1.0-F)*(1.0-metal);
  float sh = 1.0; if (uShadowMode>0 && ndl>0.0) sh = shadowAt(vLight, ndl);
  vec3 direct = (kd*albedo/3.14159 + spec)*uKeyCol*ndl*sh;
  vec3 amb = mix(uGndAmb, uSkyAmb, N.y*0.5+0.5)*albedo;
  vec3 R = reflect(-V,N);
  vec3 envc = mix(uGndAmb, uSkyAmb, clamp(R.y*0.5+0.5,0.0,1.0));
  vec3 fr = F0 + (max(vec3(1.0-rough),F0)-F0)*pow(1.0-ndv,5.0);
  vec3 col = direct + amb + envc*fr*(1.0-rough*0.7)*0.8;
  if (uAnim==2) col += albedo*uKeyCol*pow(max(dot(-V,L),0.0),3.0)*0.25*sh;
  if (vFlag>0.5) { float pulse=0.5+0.5*sin(uTime*4.0); float rim=pow(1.0-ndv,2.0); col += vec3(0.25,0.9,0.8)*(rim*1.4+0.15*pulse); }
  float d = length(uCam - vWorld); float f = 1.0-exp(-d*uFog);
  col = mix(col, uFogCol, f);
  col *= uExposure;
  col = (col*(2.51*col+0.03))/(col*(2.43*col+0.59)+0.14);
  col = clamp(col,0.0,1.0);
  oColor = vec4(pow(col, vec3(1.0/2.2)), 1.0);
}"""

    const val FULLSCREEN_VS = """#version 300 es
out vec2 vNdc; out vec2 vUv;
void main(){
  vec2 p = vec2(float((gl_VertexID<<1)&2), float(gl_VertexID&2));
  vNdc = p*2.0-1.0; vUv = p;
  gl_Position = vec4(vNdc, 1.0, 1.0);
}"""

    const val SKY_FS = """#version 300 es
precision highp float;
precision highp int;
in vec2 vNdc;
uniform mat4 uInvVP; uniform vec3 uCam; uniform vec3 uSunDir; uniform vec3 uHorizon; uniform vec3 uZenith;
uniform vec3 uSunCol; uniform float uTime; uniform float uCloud; uniform float uNight; uniform int uOct; uniform vec3 uCloudTint;
out vec4 oColor;
float hash21(vec2 p){ p = fract(p*vec2(123.34,456.21)); p += dot(p,p+45.32); return fract(p.x*p.y); }
float hash13(vec3 p3){ p3=fract(p3*0.1031); p3+=dot(p3,p3.zyx+31.32); return fract((p3.x+p3.y)*p3.z); }
float vnoise(vec2 p){ vec2 i=floor(p); vec2 f=fract(p); f=f*f*(3.0-2.0*f);
  return mix(mix(hash21(i),hash21(i+vec2(1.0,0.0)),f.x), mix(hash21(i+vec2(0.0,1.0)),hash21(i+vec2(1.0,1.0)),f.x), f.y); }
float fbm(vec2 p, int oct){ float a=0.5; float s=0.0; for(int i=0;i<5;i++){ if(i>=oct) break; s+=vnoise(p)*a; p*=2.03; a*=0.5; } return s; }
void main(){
  vec4 w = uInvVP*vec4(vNdc,1.0,1.0);
  vec3 dir = normalize(w.xyz/w.w - uCam);
  float h = clamp(dir.y,-1.0,1.0);
  vec3 col = mix(uHorizon, uZenith, pow(clamp(h,0.0,1.0),0.55));
  if (h<0.0) col = mix(uHorizon, uHorizon*0.25, clamp(-h*3.0,0.0,1.0));
  float sd = max(dot(dir,uSunDir),0.0);
  col += uSunCol*(pow(sd,8.0)*0.25 + pow(sd,600.0)*6.0);
  float md = max(dot(dir,-uSunDir),0.0);
  col += vec3(0.7,0.8,1.0)*pow(md,900.0)*2.5*uNight;
  if (uNight>0.01 && h>0.0) {
    float s = hash13(floor(dir*120.0)); float tw = 0.6+0.4*sin(uTime*2.0+s*50.0);
    col += vec3(step(0.9965,s)*tw)*uNight*smoothstep(0.0,0.2,h);
  }
  if (h>0.02) {
    vec2 cp = dir.xz/(h+0.25)*1.6 + vec2(uTime*0.01, uTime*0.004);
    float c = fbm(cp, uOct);
    float cov = smoothstep(1.0-uCloud, 1.0-uCloud+0.28, c);
    col = mix(col, uCloudTint*(0.6+0.4*uCloud), cov*smoothstep(0.02,0.2,h)*0.9);
  }
  col = 1.0 - exp(-col*1.2);
  oColor = vec4(pow(col, vec3(1.0/2.2)), 1.0);
}"""

    const val WATER_VS = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=1) in float aDepth;
uniform mat4 uVP; uniform float uTime; uniform float uSea; uniform float uSeaOff; uniform int uQuality;
out vec3 vWorld; out float vDepth;
void main(){
  float depth = aDepth + uSeaOff;
  vec3 p = aPos; p.y = uSea + uSeaOff;
  if (uQuality > 0) {
    float amp = 0.035*clamp(depth,0.0,1.0);
    p.y += amp*(sin(p.x*1.7+uTime*1.3) + sin(p.z*2.3-uTime*1.7) + sin((p.x+p.z)*3.1+uTime*2.2)*0.5);
  }
  vWorld = p; vDepth = depth;
  gl_Position = uVP*vec4(p,1.0);
}"""

    const val WATER_FS = """#version 300 es
precision highp float;
precision highp int;
in vec3 vWorld; in float vDepth;
uniform vec3 uCam; uniform vec3 uKeyDir; uniform vec3 uKeyCol; uniform vec3 uHorizon; uniform vec3 uZenith;
uniform vec3 uShallow; uniform vec3 uDeep; uniform vec3 uFogCol; uniform float uFog; uniform float uTime;
uniform float uRain; uniform int uQuality;
out vec4 oColor;
void main(){
  if (vDepth < 0.0) discard;
  vec3 V = normalize(uCam - vWorld);
  vec3 N = vec3(0.0,1.0,0.0);
  if (uQuality > 0) {
    float dx = cos(vWorld.x*3.0+uTime*1.3)*0.08 + cos(vWorld.x*7.0+vWorld.z*5.0-uTime*2.0)*0.05;
    float dz = cos(vWorld.z*3.4-uTime*1.1)*0.08 + cos(vWorld.z*6.0-vWorld.x*4.0+uTime*1.7)*0.05;
    if (uRain > 0.01) { vec2 q = fract(vWorld.xz*2.5)-0.5; float r = length(q); float rip = sin(r*40.0-uTime*12.0)*smoothstep(0.5,0.1,r)*0.12*uRain; dx += rip; dz += rip; }
    N = normalize(vec3(dx,1.0,dz));
  }
  float ndv = max(dot(N,V),0.0);
  float fres = 0.02 + 0.98*pow(1.0-ndv,5.0);
  vec3 body = mix(uShallow, uDeep, smoothstep(0.0,2.2,vDepth));
  vec3 R = reflect(-V,N);
  vec3 sky = mix(uHorizon, uZenith, clamp(R.y,0.0,1.0));
  vec3 col = mix(body, sky, clamp(fres*1.1,0.0,1.0));
  vec3 H = normalize(V+normalize(uKeyDir));
  col += uKeyCol*pow(max(dot(N,H),0.0), 160.0)*1.5;
  float a = clamp(0.35 + vDepth*1.4, 0.0, 0.93);
  if (uQuality > 1) {
    float foam = smoothstep(0.32, 0.0, vDepth + 0.05*sin(vWorld.x*6.0+uTime*1.5)*sin(vWorld.z*6.0-uTime*1.2));
    col = mix(col, vec3(0.9,0.97,1.0), foam*0.75); a = max(a, foam*0.9);
  }
  a *= smoothstep(0.0, 0.12, vDepth);
  float d = length(uCam - vWorld); float f = 1.0-exp(-d*uFog);
  col = mix(col, uFogCol, f);
  col = 1.0 - exp(-col*1.2);
  oColor = vec4(pow(col, vec3(1.0/2.2)), a);
}"""

    const val DOME_VS = """#version 300 es
layout(location=0) in vec3 aPos;
layout(location=1) in vec3 aNrm;
uniform mat4 uVP;
out vec3 vW; out vec3 vN;
void main(){ vW = aPos; vN = aNrm; gl_Position = uVP*vec4(aPos,1.0); }"""

    const val DOME_FS = """#version 300 es
precision highp float;
in vec3 vW; in vec3 vN;
uniform vec3 uCam; uniform vec3 uKeyDir; uniform vec3 uKeyCol; uniform vec3 uHorizon; uniform vec3 uZenith;
out vec4 oColor;
void main(){
  vec3 N = normalize(vN); vec3 V = normalize(uCam - vW);
  if (dot(N,V) < 0.0) discard;
  float ndv = dot(N,V); float fr = pow(1.0-ndv,3.0);
  vec3 R = reflect(-V,N);
  vec3 sky = mix(uHorizon, uZenith, clamp(R.y,0.0,1.0));
  float sp = pow(max(dot(R,normalize(uKeyDir)),0.0), 90.0);
  vec3 col = sky*0.55 + uKeyCol*sp*0.8;
  float a = 0.03 + 0.5*fr + sp*0.5;
  oColor = vec4(pow(1.0-exp(-col*1.3), vec3(1.0/2.2)), clamp(a,0.0,0.85));
}"""

    const val RAIN_VS = """#version 300 es
uniform mat4 uVP; uniform float uTime; uniform vec3 uWind; uniform float uFrac; uniform float uRadius;
out float vA;
float hash(float n){ return fract(sin(n*12.9898)*43758.5453); }
void main(){
  int id = gl_VertexID >> 1; bool top = (gl_VertexID & 1) == 0;
  float fid = float(id);
  float h1 = hash(fid); float h2 = hash(fid+17.3); float h3 = hash(fid+91.7);
  if (hash(fid+3.3) > uFrac) { gl_Position = vec4(2.0,2.0,2.0,1.0); vA = 0.0; return; }
  float fall = fract(h3 + uTime*(0.9+h1*0.3));
  vec3 pos = vec3((h1-0.5)*2.0*uRadius, 14.0 - fall*16.0, (h2-0.5)*2.0*uRadius);
  pos.xz += uWind.xz*fall*3.0;
  if (!top) pos += vec3(-uWind.x*0.08, 0.7, -uWind.z*0.08);
  vA = top ? 0.5 : 0.1;
  gl_Position = uVP*vec4(pos,1.0);
}"""

    const val RAIN_FS = """#version 300 es
precision highp float;
in float vA; uniform float uIntensity;
out vec4 oColor;
void main(){ oColor = vec4(0.72,0.82,0.95, vA*uIntensity); }"""

    const val MOTE_VS = """#version 300 es
uniform mat4 uVP; uniform float uTime; uniform float uCount; uniform vec3 uWind; uniform float uSize;
out float vA;
float hash(float n){ return fract(sin(n*12.9898)*43758.5453); }
void main(){
  float id = float(gl_VertexID);
  if (id > uCount) { gl_Position = vec4(2.0,2.0,2.0,1.0); gl_PointSize = 0.0; vA = 0.0; return; }
  vec3 h = vec3(hash(id), hash(id+7.1), hash(id+19.3));
  float ang = h.x*6.2831; float rad = sqrt(h.y)*17.0;
  float t = uTime*0.2 + h.z*30.0;
  vec3 p = vec3(cos(ang)*rad + sin(t*1.7+h.x*9.0)*1.2 + uWind.x*sin(t)*2.0,
                0.8 + h.z*3.5 + sin(t*1.3+id)*0.4,
                sin(ang)*rad + cos(t*1.3+h.y*9.0)*1.2 + uWind.z*sin(t)*2.0);
  vA = 0.5+0.5*sin(t*4.0+id);
  gl_Position = uVP*vec4(p,1.0);
  gl_PointSize = uSize/gl_Position.w;
}"""

    const val MOTE_FS = """#version 300 es
precision highp float;
in float vA; uniform vec3 uColor; uniform float uAlpha;
out vec4 oColor;
void main(){ float a = smoothstep(0.5,0.0,length(gl_PointCoord-0.5)); oColor = vec4(uColor, a*uAlpha*(0.35+0.65*vA)); }"""

    const val BLUR_FS = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uTex; uniform vec2 uDir; uniform int uMode;
out vec4 oColor;
void main(){
  if (uMode==0) {
    vec2 o = uDir*0.5;
    oColor = (texture(uTex,vUv+o)+texture(uTex,vUv-o)+texture(uTex,vUv+vec2(o.x,-o.y))+texture(uTex,vUv+vec2(-o.x,o.y)))*0.25;
  } else {
    vec3 c = texture(uTex,vUv).rgb*0.227;
    c += (texture(uTex,vUv+uDir*1.385).rgb + texture(uTex,vUv-uDir*1.385).rgb)*0.316;
    c += (texture(uTex,vUv+uDir*3.231).rgb + texture(uTex,vUv-uDir*3.231).rgb)*0.070;
    oColor = vec4(c,1.0);
  }
}"""

    const val COMPOSITE_FS = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uScene; uniform sampler2D uBlur; uniform int uBloom; uniform int uDof;
out vec4 oColor;
void main(){
  vec3 c = texture(uScene, vUv).rgb;
  if (uBloom>0 || uDof>0) {
    vec3 b = texture(uBlur, vUv).rgb;
    if (uDof>0) { float m = smoothstep(0.22,0.6,abs(vUv.y-0.45)); c = mix(c, b, m*0.85); }
    if (uBloom>0) c += max(b-0.6,0.0)*0.9;
  }
  vec2 q = vUv-0.5; c *= 1.0 - dot(q,q)*0.55;
  oColor = vec4(c,1.0);
}"""
}
