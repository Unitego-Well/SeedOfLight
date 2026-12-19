package org.unitego.seedoflight.api.client.pit;

import java.util.regex.Pattern;

public final class PitTerrainShaders {
	private static final Pattern VERSION = Pattern.compile("\\A(?:\\s++|\\uFEFF|//[^\\r\\n]*|/\\*[\\s\\S]*?\\*/)*+#[\\t ]*version\\b[^\\r\\n]*");
	private static final String MASK = """
			in vec3 lobecorpPitPosition;
			layout(std140) uniform LobecorpPitMask {
			    vec4 lobecorpPitCamera;
			    vec4 lobecorpPitReserved;
			    ivec4 lobecorpPitBuckets[64];
			    vec4 lobecorpPitHoles[900];
			};
			bool lobecorpPitCell(ivec3 cell) {
			    uint hash = (uint(cell.x) * 73856093u ^ uint(cell.y) * 19349663u ^ uint(cell.z) * 83492791u) & 255u;
			    int group = lobecorpPitBuckets[int(hash >> 2u)][int(hash & 3u)];
			    int start = group >> 16;
			    int end = start + (group & 65535);
			    for (int index = start; index < end; ++index) {
			        int base = index * 3;
			        if (any(notEqual(lobecorpPitHoles[base + 2].xyz, vec3(cell)))) continue;
			        vec4 origin = lobecorpPitHoles[base];
			        vec3 axis = lobecorpPitHoles[base + 1].xyz;
			        vec3 relative = lobecorpPitPosition - origin.xyz;
			        vec3 offset = relative - axis * dot(relative, axis);
			        if (dot(offset, offset) > origin.w * origin.w) continue;
			        vec3 radial = normalize(cross(axis, abs(axis.y) < 0.9 ? vec3(0, 1, 0) : vec3(1, 0, 0)));
			        vec3 tangent = cross(axis, radial);
			        vec2 planar = vec2(dot(offset, radial), dot(offset, tangent));
			        float sector = 0.3926990817;
			        float angle = (floor(atan(planar.y, planar.x) / sector) + 0.5) * sector;
			        if (dot(planar, vec2(cos(angle), sin(angle))) < origin.w * 0.9807852804) return true;
			    }
			    return false;
			}
			bool lobecorpInPit() {
			    if (lobecorpPitCamera.w == 0.0) return false;
			    vec3 grid = lobecorpPitPosition + lobecorpPitCamera.xyz;
			    ivec3 first = ivec3(floor(grid - 0.001));
			    ivec3 last = ivec3(floor(grid + 0.001));
			    for (int X = first.x; X <= last.x; ++X)
			        for (int Y = first.y; Y <= last.y; ++Y)
			            for (int Z = first.z; Z <= last.z; ++Z)
			                if (lobecorpPitCell(ivec3(X, Y, Z))) return true;
			    return false;
			}
			void main() {
			    if (lobecorpInPit()) discard;
			    lobecorpOriginalMain();
			}
			""";

	private PitTerrainShaders() {}

	public static String vertex(String source, String position) {
		return wrap(source, "\nout vec3 lobecorpPitPosition;\nvoid main() {\n    lobecorpOriginalMain();\n    lobecorpPitPosition = "
				+ position + ";\n}\n");
	}

	public static String fragment(String source) {
		if (!supports(source)) {
			return source;
		}
		return wrap(source.replaceAll("layout\\s*\\(\\s*early_fragment_tests\\s*\\)\\s*in\\s*;", ""), "\n" + MASK);
	}

	public static boolean supports(String source) {
		return source != null && !source.isBlank();
	}

	private static String wrap(String source, String suffix) {
		if (!supports(source)) {
			return source;
		}

		var version = VERSION.matcher(source);
		int start = version.find() ? version.end() : (source.startsWith("\uFEFF") ? 1 : 0);
		return source.substring(0, start) + "\n#define main lobecorpOriginalMain\n"
				+ source.substring(start) + "\n#undef main\n" + suffix;
	}
}
