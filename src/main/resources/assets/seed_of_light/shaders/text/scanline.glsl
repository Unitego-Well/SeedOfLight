float band = pow(max(0.0, cos(6.283185 * (uv.y - time))), 5.0);
return vec4(mix(current.rgb, vec3(0.35, 0.9, 1.0), band * (0.15 + 0.12 * float(level))), current.a);
