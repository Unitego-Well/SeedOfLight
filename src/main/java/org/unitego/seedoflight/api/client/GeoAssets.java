package org.unitego.seedoflight.api.client;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.animatable.GeoItem;
import com.geckolib.animatable.client.GeoRenderProvider;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoItemRenderer;
import com.geckolib.renderer.base.BoneSnapshots;
import com.geckolib.renderer.base.GeoRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import org.unitego.seedoflight.api.animation.pose.LcSkeletalPose;

public class GeoAssets<Subject extends GeoAnimatable> extends GeoModel<Subject> {
	private final Identifier model;
	private final Identifier texture;

	public GeoAssets(Identifier model) {
		this.model = model;
		this.texture = texture(model);
	}

	public static Identifier texture(Identifier model) {
		return model.withPath("geckolib/textures/" + model.getPath() + ".png");
	}

	public static void apply(LcSkeletalPose pose, BoneSnapshots snapshots) {
		pose.bones().forEach((name, transform) -> snapshots.get(name).ifPresent(snapshot -> {
			var position = transform.position();
			var angles = pose.rotationAngles(name);
			var scale = transform.scale();
			snapshot.setTranslation((float) position.x * 16, (float) position.y * 16, (float) -position.z * 16);
			snapshot.setRotation((float) -angles.x, (float) angles.y, (float) -angles.z);
			snapshot.setScale((float) scale.x, (float) scale.y, (float) scale.z);
		}));
	}

	@Override public Identifier getModelResource(GeoRenderState state) { return model; }
	@Override public Identifier getTextureResource(GeoRenderState state) { return texture; }
	@Override public Identifier getAnimationResource(Subject subject) { return model; }

	public static <Held extends Item & GeoItem> GeoRenderProvider held(Identifier model) {
		return new GeoRenderProvider() {
			private final GeoItemRenderer<Held> renderer = new GeoItemRenderer<>(new GeoAssets<Held>(model));
			@Override public GeoItemRenderer<?> getGeoItemRenderer() { return renderer; }
		};
	}
}
