package dev.jenoxx.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Einstiegspunkt des JenoXx Clients.
 * Mod-Menue: Rechte Umschalt-Taste (aenderbar in den Steuerungs-Einstellungen).
 * Hotkeys und alle Einstellungen der Module stellst du im Mod-Menue pro Modul ein.
 */
public class JenoXxClient implements ClientModInitializer {
	public static final String MOD_ID = "jenoxxclient";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Soll Discord nur JenoXx Client zeigen? */
	public static boolean ownDiscord() {
		return Settings.CL_DISCORD.bool() && Settings.CL_DISCORD_ONLY.bool();
	}

	private static final String CATEGORY = "category." + MOD_ID;

	public static KeyMapping menuKey;

	@Override
	public void onInitializeClient() {
		Settings.load();
		if (ExtraMods.standalone()) {
			Settings.CLOUD_SYNC.hiddenInMenu(); // ohne Launcher kein Cloud Sync
		}
		ChatHistory.startup();
		repairPackMeta();
		Hooks.check();

		menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key." + MOD_ID + ".menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY));

		ClientTickEvents.START_CLIENT_TICK.register(ToggleSprint::tick);
		ClientTickEvents.START_CLIENT_TICK.register(Tv::aim);
		ClientTickEvents.END_CLIENT_TICK.register(JenoXxClient::onTick);
		UpdateCheck.start();
		Hotwire.tidy();
		ClientTickEvents.END_CLIENT_TICK.register(LightOverlay::tick);
		ClientTickEvents.END_CLIENT_TICK.register(client -> ChatHistory.tick());
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			DiscordAccount.tick();
			EssentialQuiet.tick();
		});
		ClientTickEvents.END_CLIENT_TICK.register(DiscordStatus::tick);
		ClientTickEvents.END_CLIENT_TICK.register(ChestSearch::tick);
		ClientTickEvents.END_CLIENT_TICK.register(KillSound::tick);
		ClientTickEvents.END_CLIENT_TICK.register(JxHuds::tick);
		ClientTickEvents.END_CLIENT_TICK.register(ExtraMods::tick);
		NewMods.init();
		ClientLifecycleEvents.CLIENT_STOPPING.register(ExtraMods::restore);
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
			if (world.isClientSide()) {
				JxHuds.onAttack(Minecraft.getInstance());
				ExtraMods.onAttack();
			}
			return net.minecraft.world.InteractionResult.PASS;
		});
		ClientTickEvents.END_CLIENT_TICK.register(SkinTotem::tick);
		ClientTickEvents.END_CLIENT_TICK.register(CustomInventory::tick);
		ClientTickEvents.END_CLIENT_TICK.register(ClearFluids::tick);
		ClientTickEvents.END_CLIENT_TICK.register(TexturePack::tick);
		ClientTickEvents.END_CLIENT_TICK.register(CloudSync::tick);
		ClientTickEvents.END_CLIENT_TICK.register(client -> Plus.tick());
		ClientTickEvents.END_CLIENT_TICK.register(AccountSwitch::tick);
		ClientTickEvents.END_CLIENT_TICK.register(McStory::tick);
		ClientTickEvents.END_CLIENT_TICK.register(Tv::tick);
		ClientTickEvents.END_CLIENT_TICK.register(AfkTimer::tick);
		ClientTickEvents.END_CLIENT_TICK.register(SearchScreen::tick);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> Tv.close());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> { // kommt vom Netzwerk-Thread, Texturen gehoeren dem Render-Thread
			SkinSync.clearOthers();
			CommunityCapes.clearOthers();
		}));
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide()) {
				KillSound.attacked(entity);
			}
			return net.minecraft.world.InteractionResult.PASS;
		});
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide()) {
				ChestSearch.clicked(hit.getBlockPos());
			}
			return net.minecraft.world.InteractionResult.PASS;
		});
		net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) {
				KillSound.chat(message);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> Look.update());
		WorldRenderEvents.AFTER_ENTITIES.register(HitboxRenderer::render);
		WorldRenderEvents.AFTER_ENTITIES.register(PetWorld::render);
		WorldRenderEvents.BLOCK_OUTLINE.register(BlockOverlay::onOutline);
		WorldRenderEvents.AFTER_TRANSLUCENT.register(LightOverlay::render);

		// Update 7: Shulker-Vorschau, Treffer-Partikel, 3D Skin Layers, Inventar-Suche
		net.fabricmc.fabric.api.client.rendering.v1.TooltipComponentCallback.EVENT.register(data ->
				data instanceof ShulkerPreview.Data d ? new ShulkerPreview.Client(d) : null);
		net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, ctx, flag, lines) ->
				ShulkerPreview.tooltip(stack, lines));
		net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				ParticleControl.onAttack(player, entity));
		net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback.EVENT.register(
				(type, renderer, helper, ctx) -> {
					if (renderer instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer pr) {
						helper.register(new SkinLayers3D(pr));
						helper.register(new CosmeticsLayer(pr));
					}
				});
		ErrorWatch.start();
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> ConfirmDisconnect.onScreen(screen));
		// Freunde-Meldungen auch in Menues ausserhalb einer Welt (in der Welt zeichnet sie das HUD)
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> {
			Brand.render(s, g);
			FriendGames.render(s, g, mx, my);
			if (ServerPreview.wants(s)) {
				ServerPreview.render(s, g);
			}
			if (client.level == null) {
				FriendToasts.render(g);
			} else {
				SharePopup.render(g);
			}
		}));
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> ScreenMouseEvents.allowMouseClick(screen).register((s, mx, my, button) -> !SharePopup.click(mx, my, button)));
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> ScreenMouseEvents.allowMouseClick(screen).register((s, mx, my, button) -> !FriendGames.click(s, mx, my, button)));
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			InventoryTools.onScreenInit(client, screen);
			HostButton.onInit(client, screen);
			WebLogin.onScreen(client, screen);
			BugReport.look();
			BugReport.onScreen(client, screen);
			JenoMenus.onInit(client, screen);
		});

		// erst nach Mod Menu, Flashback und Co., damit deren Knoepfe schon an ihrem Platz sind
		var late = NameIcon.ICON_FONT.withPath("late");
		ScreenEvents.AFTER_INIT.addPhaseOrdering(net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE, late);
		ScreenEvents.AFTER_INIT.register(late, (client, screen, w, h) -> ServerButton.onInit(client, screen));
		ScreenEvents.AFTER_INIT.register(late, (client, screen, w, h) -> FriendGames.onInit(client, screen));

		// Chat: Aliase, Verlauf
		ClientSendMessageEvents.MODIFY_COMMAND.register(ChatAliases::expand);
		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
				ChatHistory.restore(client, handler.registryAccess()));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ChatHistory.save());
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ChatHistory.save());
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> ChestSearch.save());
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ChestSearch.save());
		// Ab 1.21.6: als HUD-Element vor der F3-Anzeige, damit der F3-Text wie bisher oben liegt
		net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.attachElementBefore(
				net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.DEBUG, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MOD_ID, "hud"), HudOverlay::render);
		ClientLifecycleEvents.CLIENT_STOPPING.register(Features::reset);
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> MediaBridge.shutdown());

		// Klicks auf die Musik-Knoepfe (wenn ein Bildschirm mit freier Maus offen ist, z. B. Chat/Inventar)
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof net.minecraft.client.gui.screens.ChatScreen) {
				ScreenEvents.afterRender(screen).register((s, g, mx, my, delta) -> {
					ChatPick.update(mx, my);
					ChatWindows.renderOpen(g, mx, my);
					ChatMenu.render(g, mx, my);
				});
				ScreenEvents.remove(screen).register(s -> ChatMenu.close());
				ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, h2, v) -> !ChatWindows.scroll(mx, my, v));
				ScreenMouseEvents.allowMouseRelease(screen).register((s, mx, my, button) -> !ChatWindows.release(button));
			}
		});
		ScreenEvents.BEFORE_INIT.register((client, screen, w, h) -> {
			// Nur dort, wo das HUD sichtbar bleibt (Chat, Inventare). In Vollbild-Menues wie Freunde oder
			// Welt-Hosting wuerden sonst Klicks "durch" das Menue auf Stoppuhr/Timer/Musik fallen.
			if (!(screen instanceof net.minecraft.client.gui.screens.ChatScreen
					|| screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen)) {
				return;
			}
			ScreenMouseEvents.allowMouseClick(screen).register((s, mx, my, button) ->
					!(ChatClicks.onClick(s, mx, my, button) || MusicHud.handleClick(mx, my, button)
							|| TimerHud.handleClick(mx, my, button) || StopwatchHud.handleClick(mx, my, button)
							|| Calculator.handleClick(mx, my, button)));
		});

		// Waypoints teilen: geteilte Waypoints im Chat in einen klickbaren Link verwandeln
		ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) ->
				!Waypoints.intercept(message, sender != null ? sender.getName() : null));
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) ->
				overlay || !Waypoints.intercept(message, null));
		// Zusaetzliche Absicherung: der "Add"-Befehl wird nie an den Server geschickt
		ClientSendMessageEvents.ALLOW_COMMAND.register(command -> !Waypoints.handleCommand(command));

		// Dritte Absicherung: /jxwadd ist ein reiner Client-Befehl (wird nie an den Server geschickt)
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
				dispatcher.register(ClientCommandManager.literal("jxwadd")
						.then(ClientCommandManager.argument("code", StringArgumentType.greedyString())
								.executes(ctx -> {
									Waypoints.handleCommand("jxwadd " + StringArgumentType.getString(ctx, "code"));
									return 1;
								}))));

		// /jxmsg <Name> <Text>: Nachricht ueber den JenoXx-Freunde-Server (Chat-Menue "JenoXx message")
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
				dispatcher.register(ClientCommandManager.literal("jxmsg")
						.then(ClientCommandManager.argument("name", StringArgumentType.word())
								.then(ClientCommandManager.argument("text", StringArgumentType.greedyString())
										.executes(ctx -> {
											FriendClient.message(StringArgumentType.getString(ctx, "name"), StringArgumentType.getString(ctx, "text"));
											return 1;
										})))));

		LOGGER.info("JenoXx Client geladen.");
	}

	/** Menue-Taste aus den Client-Einstellungen auf die Minecraft-Taste uebertragen. */
	private static void syncMenuKey(Minecraft mc) {
		if (menuKey == null) {
			return;
		}
		var want = Settings.CL_MENU_KEY.getKey();
		if (!Settings.CL_MENU_KEY.isKeyBound()) {
			return;
		}
		if (!menuKey.saveString().equals(want.getName())) {
			menuKey.setKey(want);
			net.minecraft.client.KeyMapping.resetMapping();
			mc.options.save();
		}
	}

	private static void onTick(Minecraft mc) {
		while (menuKey.consumeClick()) {
			boolean leftShift = InputConstants.isKeyDown(mc.getWindow().getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT);
			if (leftShift && ModSettingsScreen.lastModule != null && Settings.CL_LAST_MOD.bool()) {
				// Links-Shift halten + Rechts-Shift: zuletzt geoeffnete Mod direkt oeffnen
				mc.setScreen(new ModSettingsScreen(new ModMenuScreen(mc.screen), ModSettingsScreen.lastModule));
			} else {
				mc.setScreen(new HudEditorScreen(mc.screen));
			}
		}

		// Hotkeys der Module: nur im Spiel (nicht in Menues/Chat), direkt per GLFW abgefragt.
		long window = mc.getWindow().getWindow();
		boolean free = mc.screen == null && mc.player != null;
		boolean dirty = false;
		for (ClientModule m : ClientModule.ALL) {
			boolean down = free && m.isKeyDown(window) && (m.wasDown || !Bench.wants(m) && !SharePopup.wants(m));
			m.held = down;
			boolean rising = down && !m.wasDown;
			if (m.keyMode != null) {
				// Module mit Hold/Toggle (z. B. Zoom): Taste steuert "aktiv", nicht "eingeschaltet"
				if (m.hold()) {
					m.active = down;
				} else if (rising) {
					m.active = !m.active;
				}
			} else if (rising) {
				m.toggle();
				dirty = true;
				if (m.notify.bool()) {
					mc.player.displayClientMessage(Component.literal(
							m.name + ": " + (m.enabled ? "on" : "off")), true);
				}
			}
			m.wasDown = down;
		}
		// Zusaetzliche Tasten einzelner Module (z. B. Musik: Play/Pause, Weiter, Zurueck)
		for (ClientModule m : ClientModule.ALL) {
			for (Setting s : m.settings) {
				if (s.type != Setting.Type.KEY || s.action == null) {
					continue;
				}
				boolean d = free && m.enabled && ClientModule.isDown(window, s.getKey());
				if (d && !s.wasDown) {
					s.action.run();
				}
				s.wasDown = d;
			}
		}
		if (dirty) {
			Settings.save();
		}

		if (!Settings.MUSIC.enabled && !MediaBridge.wanted()) { // Lyrics und JenoXx+ brauchen sie auch ohne Musik-HUD
			MediaBridge.shutdown();
		}

		Features.updateFullbright(mc, Settings.FULLBRIGHT.enabled);
		Features.tickZoom(mc, Settings.ZOOM.enabled && Settings.ZOOM.active);
		Features.tickFreelook(mc, Settings.FREELOOK.enabled && Settings.FREELOOK.active && mc.screen == null);
		ReportExtra.tick(mc);
		TimerHud.tick(mc);
		Waypoints.tick(mc);
		Features.tickTime();
		GlintColorizer.tick(mc);
		InfoHuds.tick(mc);
		Borderless.tick(mc);
		FpsCheck.tick(mc);
		HostWorld.tick(mc);
		FriendClient.tick(mc);
		Emotes.tick(mc);
		PetWorld.tick(mc);
		HitColor.tick(mc);
		Pings.tick();
		Streamer.tick(mc);
		syncMenuKey(mc);
		InventoryTools.tick(mc);
	}

	/**
	 * Von JenoXx erzeugte Ressourcenpakete aelterer Versionen haben noch kein min_format/max_format - ab 1.21.9
	 * lehnt Minecraft sie dann ab ("missing mandatory fields"). Beim Start reparieren.
	 */
	private static void repairPackMeta() {
		java.nio.file.Path root = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("resourcepacks");
		try (var dirs = java.nio.file.Files.newDirectoryStream(root, "JenoXx*")) {
			for (java.nio.file.Path d : dirs) {
				java.nio.file.Path meta = d.resolve("pack.mcmeta");
				if (!java.nio.file.Files.isRegularFile(meta)) {
					continue;
				}
				String s = java.nio.file.Files.readString(meta);
				if (s.contains("min_format")) {
					continue;
				}
				var m = java.util.regex.Pattern.compile("\"description\"\\s*:\\s*(\"(?:[^\"\\\\]|\\\\.)*\")").matcher(s);
				String desc = m.find() ? m.group(1) : "\"Made by JenoXx Client\"";
				java.nio.file.Files.writeString(meta, "{\"pack\":{\"pack_format\":34,\"supported_formats\":[0,999],\"min_format\":0,"
						+ "\"max_format\":999,\"description\":" + desc + "}}");
			}
		} catch (Exception ignored) {
			// kein Ordner / nicht lesbar: nichts zu tun
		}
	}
}
