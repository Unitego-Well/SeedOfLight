float luminance = dot(current.rgb, vec3(0.2126, 0.7152, 0.0722));
vec3 gold = vec3(1.0, 0.62, 0.14) * (0.25 + 0.75 * luminance);
return vec4(mix(current.rgb, gold, 0.4 + 0.2 * float(level)), current.a);
