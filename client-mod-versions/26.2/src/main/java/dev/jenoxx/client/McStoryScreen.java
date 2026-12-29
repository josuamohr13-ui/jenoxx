package dev.jenoxx.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * MCStory: Storys der anderen ansehen (24 Stunden), liken, disliken, kommentieren und eigene Screenshots
 * hochladen. Drei Ansichten: Feed, eine Story im Detail, Upload (Screenshot waehlen + Text).
 */
public class McStoryScreen extends Screen {
	private final Screen parent;
	private int px, py, pw, ph;
	/** beta.70: im gemeinsamen Menue-Rahmen (Seitenleiste) und in fester Menue-Groesse wie die anderen Seiten. */
	private float uiScale = 1f;
	private MenuFrame f;
	private int scroll;
	private final Glide glide = new Glide(), commentGlide = new Glide();
	private int commentMax;
	private int view; // 0 Feed, 1 Story, 2 Upload
	private String status = "Loading stories ...";
	private boolean statusError;
	private boolean busy;

	private static McStory.Feed feed = new McStory.Feed(List.of(), "", false);
	private McStory.Story open;
	private List<McStory.Comment> comments = List.of();
	private int commentScroll;
	private FlatEditBox commentBox;
	private static String commentDraft = "";

	private List<File> shots = List.of();
	private File picked;
	private static String caption = "";

	/** Geladene Bilder: "s:<id>" (Story) oder "f:<datei>" (eigener Screenshot). */
	private static final Map<String, Img> IMAGES = new HashMap<>();
	private static int counter;

	private record Img(Identifier loc, int w, int h) {}

	private static final Img LOADING = new Img(null, 0, 0);
	/** Eigene Threads fuers Verkleinern (warten auf Downloads im McStory-Pool, darum nicht derselbe Pool). */
	private static final java.util.concurrent.ExecutorService LOADER = java.util.concurrent.Executors.newFixedThreadPool(3, r -> {
		Thread t = new Thread(r, "JenoXx MCStory images");
		t.setDaemon(true);
		return t;
	});

	public McStoryScreen(Screen parent) {
		super(Component.literal("MCStory"));
		this.parent = parent;
	}

	// ---------- Layout ----------

	private int cx() {
		return px + 14;
	}

	private int cw() {
		return pw - 28;
	}

	private int top() {
		return py + 40;
	}

	private int bottom() {
		return py + ph - 12;
	}

	private int cols() {
		return Math.max(1, (cw() + 8) / (150 + 8));
	}

	private int cardW() {
		return (cw() - (cols() - 1) * 8) / cols();
	}

	private int cardH() {
		return cardW() * 9 / 16 + 30;
	}

	@Override
	protected void init() {
		uiScale = MenuFrame.scale();
		f = MenuFrame.layout((int) (width / uiScale), (int) (height / uiScale));
		px = f.cx - 14;
		py = f.cy - 12;
		pw = f.cw + 28;
		ph = f.py + f.ph - py;
		int bx = px + pw - 8;
		if (view == 0) {
			addRenderableWidget(new GlassButton(bx - 196, py + 12, 104, 20, "+ Post screenshot", 1, b -> openUpload()));
			addRenderableWidget(new GlassButton(bx - 86, py + 12, 80, 20, "Refresh", 0, b -> refresh()));
		} else if (view == 1 && open != null) {
			int rx = detailRightX(), rw = px + pw - 14 - rx;
			int half = (rw - 4) / 2;
			addRenderableWidget(new GlassButton(rx, py + 74, half, 20, "Like " + open.likes(), open.my() == 1 ? 2 : 0, b -> vote(open.my() == 1 ? 0 : 1)));
			addRenderableWidget(new GlassButton(rx + half + 4, py + 74, rw - half - 4, 20, "Dislike " + open.dislikes(), open.my() == -1 ? 3 : 0, b -> vote(open.my() == -1 ? 0 : -1)));
			int ox = open.mine() || feed.owner() ? bx - 86 - 116 : bx - 116;
			addRenderableWidget(new GlassButton(ox, py + 12, 110, 20, "Open in browser", 0, b -> McStory.openStoryPage(String.valueOf(open.id()))));
			commentBox = new FlatEditBox(font, rx, bottom() - 20, rw - 56, 20, Component.literal("Comment"));
			commentBox.setMaxLength(200);
			commentBox.setHint(Component.literal("Write a comment ..."));
			commentBox.setValue(commentDraft);
			commentBox.setResponder(s -> commentDraft = s);
			addRenderableWidget(commentBox);
			addRenderableWidget(new GlassButton(rx + rw - 52, bottom() - 20, 52, 20, "Send", 1, b -> sendComment()));
			addRenderableWidget(new GlassButton(px + 14, py + 12, 60, 20, "< Back", 0, b -> setView(0)));
			if (open.mine() || feed.owner()) {
				addRenderableWidget(new GlassButton(bx - 86, py + 12, 80, 20, "Delete", 3, b -> deleteStory()));
			}
		} else if (view == 2) {
			addRenderableWidget(new GlassButton(px + 14, py + 12, 60, 20, "< Back", 0, b -> setView(0)));
			FlatEditBox cap = new FlatEditBox(font, cx(), bottom() - 20, cw() - 96, 20, Component.literal("Caption"));
			cap.setMaxLength(120);
			cap.setHint(Component.literal("Caption (optional)"));
			cap.setValue(caption);
			cap.setResponder(s -> caption = s);
			addRenderableWidget(cap);
			GlassButton post = new GlassButton(cx() + cw() - 90, bottom() - 20, 90, 20, busy ? "Posting ..." : "Post story", 2, b -> post());
			post.active = picked != null && !busy;
			addRenderableWidget(post);
		}
		if (view == 0 && feed.stories().isEmpty() && !busy) {
			refresh();
		}
	}

	private void setView(int v) {
		view = v;
		scroll = 0;
		commentScroll = 0;
		rebuildWidgets();
	}

	private void setStatus(String s, boolean err) {
		status = s;
		statusError = err;
	}

	private void ui(Runnable r) {
		Minecraft.getInstance().execute(() -> {
			if (Minecraft.getInstance().gui.screen() == this) {
				r.run();
			}
		});
	}

	// ---------- Aktionen ----------

	private void refresh() {
		busy = true;
		setStatus("Loading stories ...", false);
		McStory.list(r -> ui(() -> {
			busy = false;
			if (r.error() != null) {
				setStatus(r.error(), true);
				return;
			}
			feed = McStory.parseFeed(r.json());
			setStatus(feed.stories().isEmpty() ? "No stories yet - post the first one!" : "", false);
			if (open != null) {
				for (McStory.Story s : feed.stories()) {
					if (s.id() == open.id()) {
						open = s;
					}
				}
			}
			rebuildWidgets();
		}));
	}

	private void openStory(McStory.Story s) {
		open = s;
		comments = List.of();
		setView(1);
		loadComments();
	}

	private void loadComments() {
		long id = open.id();
		McStory.comments(id, list -> ui(() -> {
			if (open != null && open.id() == id) {
				comments = list;
			}
		}));
	}

	private void vote(int v) {
		McStory.Story s = open;
		McStory.vote(s.id(), v, r -> ui(() -> {
			if (r.error() != null) {
				setStatus(r.error(), true);
				return;
			}
			open = new McStory.Story(s.id(), s.name(), s.created(), s.caption(), r.json().get("likes").getAsInt(),
					r.json().get("dislikes").getAsInt(), r.json().get("comments").getAsInt(), v, s.mine());
			replaceInFeed(open);
			rebuildWidgets();
		}));
	}

	private void replaceInFeed(McStory.Story s) {
		List<McStory.Story> list = new ArrayList<>(feed.stories());
		list.replaceAll(x -> x.id() == s.id() ? s : x);
		feed = new McStory.Feed(list, feed.me(), feed.owner());
	}

	private void sendComment() {
		String text = commentDraft.trim();
		if (text.isEmpty() || open == null) {
			return;
		}
		McStory.Story s = open;
		McStory.comment(s.id(), text, r -> ui(() -> {
			if (r.error() != null) {
				setStatus(r.error(), true);
				return;
			}
			commentDraft = "";
			open = new McStory.Story(s.id(), s.name(), s.created(), s.caption(), s.likes(), s.dislikes(),
					r.json().get("comments").getAsInt(), s.my(), s.mine());
			replaceInFeed(open);
			setStatus("", false);
			loadComments();
			rebuildWidgets();
		}));
	}

	private void deleteStory() {
		long id = open.id();
		McStory.delete(id, r -> ui(() -> {
			if (r.error() != null) {
				setStatus(r.error(), true);
				return;
			}
			List<McStory.Story> list = new ArrayList<>(feed.stories());
			list.removeIf(x -> x.id() == id);
			feed = new McStory.Feed(list, feed.me(), feed.owner());
			open = null;
			setStatus("Story deleted.", false);
			setView(0);
		}));
	}

	private void openUpload() {
		File[] fs = McStory.screenshotDir().listFiles((d, n) -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".png"));
		List<File> list = fs == null ? new ArrayList<>() : new ArrayList<>(Arrays.asList(fs));
		list.sort(Comparator.comparingLong(File::lastModified).reversed());
		shots = list.subList(0, Math.min(24, list.size()));
		picked = shots.isEmpty() ? null : shots.get(0);
		setStatus(shots.isEmpty() ? "No screenshots yet - press F2 in game." : "", false);
		setView(2);
	}

	private void post() {
		if (picked == null || busy) {
			return;
		}
		busy = true;
		setStatus("Uploading ...", false);
		rebuildWidgets();
		McStory.upload(picked.toPath(), caption.trim(), r -> ui(() -> {
			busy = false;
			if (r.error() != null) {
				setStatus(r.error(), true);
				rebuildWidgets();
				return;
			}
			caption = "";
			setStatus("Posted!", false);
			view = 0;
			refresh();
		}));
	}

	// ---------- Bilder ----------

	private static Img image(String key, java.util.function.Supplier<byte[]> load, int maxW) {
		Img have = IMAGES.get(key);
		if (have != null) {
			return have;
		}
		IMAGES.put(key, LOADING);
		LOADER.execute(() -> {
			try {
				byte[] data = load.get();
				if (data == null) {
					return;
				}
				byte[] png = scaledPng(data, maxW);
				Minecraft.getInstance().execute(() -> {
					try {
						NativeImage img = NativeImage.read(png);
						Identifier loc = Identifier.fromNamespaceAndPath(JenoXxClient.MOD_ID, "mcstory_" + (counter++));
						Minecraft.getInstance().getTextureManager().register(loc, new DynamicTexture(() -> "jenoxx_mcstory", img));
						IMAGES.put(key, new Img(loc, img.getWidth(), img.getHeight()));
					} catch (Exception e) {
						JenoXxClient.LOGGER.warn("MCStory: Bild konnte nicht geladen werden", e);
					}
				});
			} catch (Exception e) {
				JenoXxClient.LOGGER.warn("MCStory: Bild konnte nicht gelesen werden", e);
			}
		});
		return LOADING;
	}

	/** Beliebiges Bild (PNG/JPEG) auf hoechstens maxW Breite bringen und als PNG liefern. */
	private static byte[] scaledPng(byte[] data, int maxW) throws java.io.IOException {
		java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(data));
		if (src == null) {
			throw new java.io.IOException("unknown image format");
		}
		int w = src.getWidth(), h = src.getHeight();
		if (w > maxW) {
			h = Math.max(1, h * maxW / w);
			w = maxW;
		}
		java.awt.image.BufferedImage argb = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D gr = argb.createGraphics();
		gr.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		gr.drawImage(src, 0, 0, w, h, null);
		gr.dispose();
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		javax.imageio.ImageIO.write(argb, "png", out);
		return out.toByteArray();
	}

	private Img storyImage(long id, int maxW) {
		return image("s:" + id + ":" + maxW, () -> McStory.image(id).join(), maxW);
	}

	private Img fileImage(File f) {
		return image("f:" + f.getName() + ":" + f.lastModified(), () -> {
			try {
				return Files.readAllBytes(f.toPath());
			} catch (Exception e) {
				return null;
			}
		}, 320);
	}

	/** Bild so gross wie moeglich in den Rahmen (Seitenverhaeltnis bleibt, Rest dunkel). */
	private void drawImage(GuiGraphicsExtractor g, Img img, int x, int y, int w, int h) {
		Ui.fill(g, x, y, w, h, 6, 0xFF0B0F17);
		if (img == null || img.loc() == null) {
			Ui.center(g, font, "loading ...", x + w / 2, y + h / 2 - 4, Ui.MUTE);
			return;
		}
		float sc = Math.min(w / (float) img.w(), h / (float) img.h());
		int dw = Math.max(1, Math.round(img.w() * sc)), dh = Math.max(1, Math.round(img.h() * sc));
		int dx = x + (w - dw) / 2, dy = y + (h - dh) / 2;
		g.blit(RenderPipelines.GUI_TEXTURED, img.loc(), dx, dy, 0f, 0f, dw, dh, dw, dh, dw, dh);
	}

	// ---------- Zeichnen ----------

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		// Neuere Versionen zeichnen den Hintergrund ausserhalb von render(): dann hier selbst skalieren
		if (!inScaled) {
			backdrop(g, mouseX, mouseY, partialTick);
			g.pose().pushMatrix();
			g.pose().scale(uiScale, uiScale);
			drawFrame(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale));
			g.pose().popMatrix();
			return;
		}
		g.pose().pushMatrix();
		g.pose().scale(1f / uiScale, 1f / uiScale);
		backdrop(g, Math.round(mouseX * uiScale), Math.round(mouseY * uiScale), partialTick);
		g.pose().popMatrix();
		drawFrame(g, mouseX, mouseY);
	}

	private boolean inScaled;

	/** Weltbild unscharf (wie auf allen JenoXx-Seiten), im Hauptmenue das normale Panorama. */
	private void backdrop(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		if (minecraft.level != null) {
			if (!Liquid.on()) {
				extractBlurredBackground(g);
			}
			Ui.iosBackdrop(g, width, height);
		} else {
			super.extractBackground(g, mouseX, mouseY, partialTick);
		}
	}

	/** Panel (und Seitenleiste) in Menue-Koordinaten. */
	private void drawFrame(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		f.drawPanel(g);
		f.drawSidebar(g, font, MenuFrame.NAV_STORY, -1, mouseX, mouseY);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		g.pose().pushMatrix();
		g.pose().scale(uiScale, uiScale);
		inScaled = true;
		renderScaled(g, (int) (mouseX / uiScale), (int) (mouseY / uiScale), partialTick);
		f.drawOverlay(g, font);
		inScaled = false;
		g.pose().popMatrix();
	}

	private void renderScaled(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(g, mouseX, mouseY, partialTick);
		switch (view) {
			case 1 -> renderStory(g, mouseX, mouseY);
			case 2 -> renderUpload(g, mouseX, mouseY);
			default -> renderFeed(g, mouseX, mouseY);
		}
		if (!status.isEmpty()) {
			int sx = view == 0 ? cx() + (int) (Ui.width(font, "MCStory", Ui.BOLD) * 1.5f) + 12 : view == 2 ? cx() + 180 : cx() + 70;
			Ui.text(g, font, Ui.fit(font, status, px + pw - 230 - sx), sx, py + 18, statusError ? Ui.RED : Ui.MUTE);
		}
	}

	private int contentHeight() {
		int n = feed.stories().size();
		return (n + cols() - 1) / cols() * (cardH() + 8);
	}

	private void renderFeed(GuiGraphicsExtractor g, int mx, int my) {
		Ui.textScaled(g, font, "MCStory", Ui.BOLD, cx(), py + 14, Ui.TEXT, 1.6f);
		int listH = bottom() - top();
		scroll = glide.step(scroll, Math.max(0, contentHeight() - listH));
		g.enableScissor(cx() - 2, top(), cx() + cw() + 2, bottom());
		List<McStory.Story> list = feed.stories();
		for (int i = 0; i < list.size(); i++) {
			McStory.Story s = list.get(i);
			int x = cx() + (i % cols()) * (cardW() + 8);
			int y = top() + (i / cols()) * (cardH() + 8) - scroll;
			if (y > bottom() || y + cardH() < top()) {
				continue;
			}
			boolean hov = my >= top() && my < bottom() && Ui.in(mx, my, x, y, cardW(), cardH());
			Ui.iosTile(g, x, y, cardW(), cardH(), 12, hov ? 1f : 0f, s.mine() ? 0.6f : 0f);
			int ih = cardW() * 9 / 16;
			drawImage(g, storyImage(s.id(), 480), x + 3, y + 3, cardW() - 6, ih - 4);
			int cwid = counts(g, 0, 0, s, false);
			Ui.text(g, font, Ui.fit(font, s.name(), cardW() - cwid - 16), x + 7, y + ih + 3, Ui.TEXT);
			counts(g, x + cardW() - cwid - 7, y + ih + 3, s, true);
			String sub = (s.caption().isEmpty() ? "" : s.caption() + " · ") + McStory.ago(s.created());
			Ui.text(g, font, Ui.fit(font, sub, cardW() - 14), x + 7, y + ih + 15, Ui.MUTE);
		}
		g.disableScissor();
	}

	/** Likes, Dislikes und Kommentare mit kleinen Symbolen. @return Breite */
	private int counts(GuiGraphicsExtractor g, int x, int y, McStory.Story s, boolean draw) {
		int[] nums = {s.likes(), s.dislikes(), s.comments()};
		int cx = x;
		for (int k = 0; k < 3; k++) {
			int col = k == 0 && s.my() == 1 ? 0xFF6BD66B : k == 1 && s.my() == -1 ? 0xFFFF8A8A : Ui.DIM;
			if (draw) {
				if (k == 2) {
					// Sprechblase
					g.fill(cx, y + 1, cx + 7, y + 6, col);
					g.fill(cx + 1, y + 6, cx + 3, y + 8, col);
				} else {
					// Pfeil hoch / runter
					for (int r = 0; r < 4; r++) {
						int ry = k == 0 ? y + 2 + r : y + 5 - r;
						g.fill(cx + 3 - r, ry, cx + 4 + r, ry + 1, col);
					}
				}
				Ui.text(g, font, String.valueOf(nums[k]), cx + 9, y, col);
			}
			cx += 9 + font.width(String.valueOf(nums[k])) + (k < 2 ? 6 : 0);
		}
		return cx - x;
	}

	private int detailRightX() {
		return px + 14 + (int) ((pw - 28) * 0.6f) + 10;
	}

	private void renderStory(GuiGraphicsExtractor g, int mx, int my) {
		if (open == null) {
			return;
		}
		int lw = (int) ((pw - 28) * 0.6f);
		drawImage(g, storyImage(open.id(), 1280), cx(), top(), lw, bottom() - top());
		int rx = detailRightX(), rw = px + pw - 14 - rx;
		Ui.text(g, font, Ui.fit(font, open.name(), rw), Ui.BOLD, rx, top() + 2, Ui.TEXT);
		Ui.text(g, font, Ui.fit(font, ("now".equals(McStory.ago(open.created())) ? "just now" : McStory.ago(open.created()) + " ago"), rw), rx, top() + 14, Ui.MUTE);
		if (!open.caption().isEmpty()) {
			Ui.text(g, font, Ui.fit(font, open.caption(), rw), rx, top() + 24, Ui.DIM);
		}
		// Kommentare
		int ly = py + 102, lh = bottom() - 26 - ly;
		Ui.text(g, font, "Comments (" + open.comments() + ")", rx, ly - 2, Ui.DIM);
		ly += 10;
		lh -= 10;
		int total = 0;
		List<String[]> lines = new ArrayList<>();
		for (McStory.Comment c : comments) {
			for (var seq : font.split(Component.literal(c.text()), rw - 6)) {
				StringBuilder sb = new StringBuilder();
				seq.accept((idx, st, cp) -> {
					sb.appendCodePoint(cp);
					return true;
				});
				lines.add(new String[] {lines.isEmpty() || !lines.get(lines.size() - 1)[0].equals(c.name() + "#" + c.id()) ? c.name() : "", sb.toString(), c.name() + "#" + c.id()});
			}
		}
		total = 0;
		for (String[] l : lines) {
			total += l[0].isEmpty() ? 10 : 21;
		}
		commentMax = Math.max(0, total - lh);
		commentScroll = commentGlide.step(commentScroll, commentMax);
		g.enableScissor(rx - 2, ly, rx + rw + 2, ly + lh);
		int y = ly - commentScroll;
		for (String[] l : lines) {
			if (!l[0].isEmpty()) {
				y += 2;
				Ui.text(g, font, l[0], rx, y, 0xFF7FB2FF);
				y += 9;
			}
			Ui.text(g, font, l[1], rx + 4, y, Ui.TEXT);
			y += 10;
		}
		if (comments.isEmpty()) {
			Ui.text(g, font, "No comments yet.", rx, ly + 2, Ui.MUTE);
		}
		g.disableScissor();
	}

	private int shotCols() {
		return Math.max(1, (cw() + 6) / (120 + 6));
	}

	private void renderUpload(GuiGraphicsExtractor g, int mx, int my) {
		Ui.text(g, font, "Post a screenshot", Ui.BOLD, cx() + 70, py + 18, Ui.TEXT);
		int cols = shotCols(), w = (cw() - (cols - 1) * 6) / cols, h = w * 9 / 16;
		int listTop = top(), listBottom = bottom() - 28;
		int rows = (shots.size() + cols - 1) / cols;
		scroll = Math.max(0, Math.min(scroll, Math.max(0, rows * (h + 6) - (listBottom - listTop))));
		g.enableScissor(cx() - 2, listTop, cx() + cw() + 2, listBottom);
		for (int i = 0; i < shots.size(); i++) {
			File f = shots.get(i);
			int x = cx() + (i % cols) * (w + 6), y = listTop + (i / cols) * (h + 6) - scroll;
			if (y > listBottom || y + h < listTop) {
				continue;
			}
			drawImage(g, fileImage(f), x, y, w, h);
			if (f.equals(picked)) {
				Ui.ring(g, x - 2, y - 2, w + 4, h + 4, 7, Ui.BLUE);
			} else if (my >= listTop && my < listBottom && Ui.in(mx, my, x, y, w, h)) {
				Ui.ring(g, x - 1, y - 1, w + 2, h + 2, 7, Ui.DIM);
			}
		}
		g.disableScissor();
	}

	// ---------- Eingabe ----------

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent jxEvent, boolean jxDouble) {
		In.dbl = jxDouble;
		In.mods = jxEvent.modifiers();
		double mx = jxEvent.x(), my = jxEvent.y();
		int button = jxEvent.button();
		mx /= uiScale;
		my /= uiScale;
		int nav = button == 0 ? f.sidebarHit(mx, my) : 0;
		if (nav != 0 && nav != MenuFrame.NAV_STORY) {
			MenuFrame.navigate(nav, parent);
			return true;
		}
		if (super.mouseClicked(In.mb(mx, my, button), In.dbl)) {
			return true;
		}
		if (view == 0 && my >= top() && my < bottom()) {
			List<McStory.Story> list = feed.stories();
			for (int i = 0; i < list.size(); i++) {
				int x = cx() + (i % cols()) * (cardW() + 8);
				int y = top() + (i / cols()) * (cardH() + 8) - scroll;
				if (Ui.in(mx, my, x, y, cardW(), cardH())) {
					openStory(list.get(i));
					return true;
				}
			}
		}
		if (view == 2) {
			int cols = shotCols(), w = (cw() - (cols - 1) * 6) / cols, h = w * 9 / 16;
			for (int i = 0; i < shots.size(); i++) {
				int x = cx() + (i % cols) * (w + 6), y = top() + (i / cols) * (h + 6) - scroll;
				if (my < bottom() - 28 && Ui.in(mx, my, x, y, w, h)) {
					picked = shots.get(i);
					rebuildWidgets();
					return true;
				}
			}
		}
		return false;
	}

	@Override
	public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent jxEvent) {
		In.mods = jxEvent.modifiers();
		return super.mouseReleased(In.mb(jxEvent.x() / uiScale, jxEvent.y() / uiScale, jxEvent.button()));
	}

	@Override
	public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent jxEvent, double dx, double dy) {
		In.mods = jxEvent.modifiers();
		return super.mouseDragged(In.mb(jxEvent.x() / uiScale, jxEvent.y() / uiScale, jxEvent.button()), dx / uiScale, dy / uiScale);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (view == 1) {
			commentGlide.wheel(commentScroll, -scrollY * 40, commentMax);
		} else {
			glide.wheel(scroll, -scrollY * 60, Math.max(0, contentHeight() - (bottom() - top())));
		}
		return true;
	}

	@Override
	public boolean keyPressed(net.minecraft.client.input.KeyEvent jxKey) {
		int key = jxKey.key(), scan = jxKey.scancode(), mods = jxKey.modifiers();
		if (view == 1 && key == 257 && commentBox != null && commentBox.isFocused()) { // Enter
			sendComment();
			return true;
		}
		if (key == 256 && view != 0) { // Escape: zurueck
			setView(0);
			return true;
		}
		return super.keyPressed(new net.minecraft.client.input.KeyEvent(key, scan, mods));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void removed() {
		// Texturen freigeben (beim naechsten Oeffnen neu laden)
		Minecraft mc = Minecraft.getInstance();
		for (Img i : IMAGES.values()) {
			if (i.loc() != null) {
				mc.getTextureManager().release(i.loc());
			}
		}
		IMAGES.clear();
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}
}
