package org.unitego.seedoflight.api.client;

import com.geckolib.animatable.GeoAnimatable;
import com.geckolib.animatable.GeoItem;
import com.geckolib.animatable.client.GeoRenderProvider;
import com.geckolib.model.GeoModel;
import com.geckolib.renderer.GeoItemRenderer;
import com.geckolib.renderer.base.GeoRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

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
