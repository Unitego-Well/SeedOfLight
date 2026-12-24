return vec4(mix(current.rgb, vec3(0.5098, 0.7294, 1.0), (1.0 + sin(glyphIndex * 0.35)) * 0.35), current.a);
