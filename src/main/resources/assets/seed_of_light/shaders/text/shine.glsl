float band = pow(max(0.0, cos(glyphIndex * 0.36 - time * 2.0)), 8.0);
return vec4(mix(current.rgb, vec3(1.0), band), current.a);
