package dev.jenoxx.client;

import dev.jenoxx.client.mixin.GuiPicturesAccessor;
import dev.jenoxx.client.mixin.GuiRendererAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;

/**
 * Fabric nimmt eigene 3D-Bilder fuers HUD nur an, bevor das HUD gebaut ist. Startet Hotwire eine Mod spaeter, tragen wir ihr Bild selbst ein.
 */
public final class HotwireGui {
	private HotwireGui() {}

	/** true = wir haben es eingetragen; false = es ist noch frueh genug, Fabric macht es selbst. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static boolean late(Object factory, Class<?> registry) {
		try {
			Field frozen = HotwireLive.field(registry, "frozen");
			if (!frozen.getBoolean(null)) {
				return false;
			}
			Minecraft mc = Minecraft.getInstance();
			Object context = context(registry, mc);
			PictureInPictureRenderer<?> r = null;
			for (Method m : factory.getClass().getMethods()) {
				if (m.getParameterCount() == 1 && !Modifier.isStatic(m.getModifiers()) && PictureInPictureRenderer.class.isAssignableFrom(m.getReturnType())) {
					m.setAccessible(true);
					r = (PictureInPictureRenderer<?>) m.invoke(factory, context);
					break;
				}
			}
			GuiPicturesAccessor gui = (GuiPicturesAccessor) ((GuiRendererAccessor) mc.gameRenderer).jenoxx$guiRenderer();
			Map<Class<? extends PictureInPictureRenderState>, PictureInPictureRenderer<?>> all = new HashMap<>(gui.jenoxx$pictures());
			all.put(r.getRenderStateClass(), r);
			gui.jenoxx$pictures(all);
			for (Field f : registry.getDeclaredFields()) {
				if (Modifier.isStatic(f.getModifiers()) && Map.class.isAssignableFrom(f.getType()) && f.getName().equals("REGISTERED_FACTORIES")) {
					f.setAccessible(true);
					((Map) f.get(null)).put(r.getRenderStateClass(), factory);
				}
			}
			return true;
		} catch (ReflectiveOperationException | RuntimeException e) {
			JenoXxClient.LOGGER.warn("Hotwire gui", e);
			return false;
		}
	}

	private static Object context(Class<?> registry, Minecraft mc) throws ReflectiveOperationException {
		for (Class<?> c : registry.getDeclaredClasses()) {
			Constructor<?>[] all = c.getDeclaredConstructors();
			if (c.isInterface() || all.length == 0) {
				continue;
			}
			Constructor<?> k = all[0];
			Object[] args = new Object[k.getParameterCount()], have = {mc, mc.renderBuffers().bufferSource(), mc.gameRenderer.getSubmitNodeStorage(), mc.gameRenderer.getFeatureRenderDispatcher()};
			for (int i = 0; i < args.length; i++) {
				for (Object h : have) {
					if (k.getParameterTypes()[i].isInstance(h)) {
						args[i] = h;
					}
				}
			}
			k.setAccessible(true);
			try {
				return k.newInstance(args);
			} catch (InvocationTargetException e) {
				throw new ReflectiveOperationException(e.getCause());
			}
		}
		throw new ClassNotFoundException("context");
	}
}
