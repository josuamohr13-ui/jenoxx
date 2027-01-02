package dev.jenoxx.client;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.metadata.LoaderModMetadata;
import net.minecraft.client.Minecraft;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LineNumberNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicInterpreter;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.Frame;
import org.spongepowered.asm.mixin.FabricUtil;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.transformer.Config;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;

import java.io.InputStream;
import java.io.OutputStream;
import java.lang.instrument.ClassDefinition;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

/**
 * Mods, die Minecraft selbst umbauen (Mixins, Access Widener), ohne Neustart einbauen.
 * <p>
 * Der JenoXx Launcher startet Minecraft dafuer mit dem freien Java von JetBrains, das laufende Klassen ganz neu aufbauen kann. Hotwire meldet
 * die Mixins der neuen Mod nach, laesst jede betroffene Klasse noch einmal durch alle Mixins laufen und tauscht sie dann auf einen Schlag aus.
 * Geht dabei etwas schief, bleibt alles, wie es war, und die Mod wartet auf den naechsten Start.
 * <p>
 * Wie man Mixin dazu bringt, spaete Dateien anzunehmen (select und "required" aus), stammt aus Fabric Hot Reload von JHVIW,
 * MIT-Lizenz, siehe assets/jenoxx-client/licenses/fabric-hot-reload.txt.
 */
final class HotwireLive {
	private static final String STATICS = "jenoxx$hotStatics", FIELDS = "jenoxx$hotFields";
	private static final int OBJECTS = 4_000_000;
	private static Instrumentation tool;
	private static Class<?> cleaner;
	private static Object boxed;
	private static Method clear, ask;
	private static Object unsafe;
	private static boolean broken;
	private static final long[] took = new long[3];

	private HotwireLive() {}

	/** Hat der Launcher das Java gestartet, das Klassen umbauen kann? */
	static boolean ready() {
		return !broken && "1".equals(System.getProperty("jenoxx.live"));
	}

	// ---------- Werkzeug holen ----------

	private static Instrumentation tool() throws Exception {
		if (tool != null) {
			return tool;
		}
		try {
			Path dir = Hotwire.game().resolve(".jenoxx-hotwire"), jar = dir.resolve("helper-" + ProcessHandle.current().pid() + ".jar");
			Files.createDirectories(dir);
			String name = HotAgent.class.getName();
			Manifest m = new Manifest();
			Attributes a = m.getMainAttributes();
			a.put(Attributes.Name.MANIFEST_VERSION, "1.0");
			a.put(new Attributes.Name("Agent-Class"), name);
			a.put(new Attributes.Name("Can-Redefine-Classes"), "true");
			a.put(new Attributes.Name("Can-Retransform-Classes"), "true");
			pack(jar, m, name);
			Class<?> vm = Class.forName("com.sun.tools.attach.VirtualMachine", true, ClassLoader.getSystemClassLoader());
			Object self = vm.getMethod("attach", String.class).invoke(null, String.valueOf(ProcessHandle.current().pid()));
			try {
				vm.getMethod("loadAgent", String.class).invoke(self, jar.toString());
			} finally {
				vm.getMethod("detach").invoke(self);
			}
			tool = (Instrumentation) ClassLoader.getSystemClassLoader().loadClass(name).getField("tool").get(null);
			if (tool == null || !tool.isRedefineClassesSupported()) {
				throw new IllegalStateException("no tool");
			}
			Path second = dir.resolve("helper2-" + ProcessHandle.current().pid() + ".jar");
			pack(second, new Manifest(), "jdk.test.whitebox.WhiteBox");
			tool.appendToBootstrapClassLoaderSearch(new java.util.jar.JarFile(second.toFile()));
			cleaner = Class.forName("jdk.test.whitebox.WhiteBox", true, null);
			boxed = cleaner.getConstructor().newInstance();
			clear = cleaner.getMethod("clearMethodState0", java.lang.reflect.Executable.class);
			return tool;
		} catch (Exception | LinkageError e) {
			broken = true;
			throw e;
		}
	}

	private static void pack(Path jar, Manifest m, String name) throws java.io.IOException {
		String file = name.replace('.', '/') + ".class";
		try (InputStream in = HotwireLive.class.getClassLoader().getResourceAsStream(file); OutputStream f = Files.newOutputStream(jar); JarOutputStream z = new JarOutputStream(f, m)) {
			z.putNextEntry(new JarEntry(file));
			in.transferTo(z);
			z.closeEntry();
		}
	}

	/**
	 * Klassen austauschen. Das Java von JetBrains vergisst dabei, in seinen Notizen ("hier kam bisher immer Klasse X an") die alten Klassen zu
	 * streichen, und stuerzt spaeter beim Optimieren darueber ab (JetBrainsRuntime, Meldung 658). Darum: Optimierer anhalten, tauschen, Notizen
	 * loeschen, weiter. Minecraft ist danach kurz etwas langsamer, bis Java alles neu gelernt hat.
	 */
	private static void swap(Instrumentation inst, List<Work> work, boolean back) throws Exception {
		if (work.isEmpty()) {
			return;
		}
		initialized(inst, Object.class);
		// Java haelt beim Tauschen selbst alle Optimierer an und wartet, bis keiner mehr arbeitet. Erst dann (Java fragt uns dabei nach den neuen
		// Klassen) darf unsere Sperre zu, sonst warten beide aufeinander.
		Method lock = cleaner.getMethod("lockCompilation");
		java.lang.instrument.ClassFileTransformer gate = new java.lang.instrument.ClassFileTransformer() {
			@Override
			public byte[] transform(ClassLoader loader, String name, Class<?> type, java.security.ProtectionDomain domain, byte[] bytes) {
				if (type != null) {
					try {
						lock.invoke(boxed);
					} catch (ReflectiveOperationException e) {
						// dann ohne Sperre
					}
				}
				return null;
			}
		};
		inst.addTransformer(gate);
		long t = System.nanoTime();
		try {
			inst.redefineClasses(work.stream().map(w -> new ClassDefinition(w.type, back ? w.old : w.now)).toArray(ClassDefinition[]::new));
		} finally {
			inst.removeTransformer(gate);
			took[0] = (System.nanoTime() - t) / 1_000_000;
			t = System.nanoTime();
			try {
				java.util.concurrent.atomic.AtomicInteger count = new java.util.concurrent.atomic.AtomicInteger();
				java.util.Arrays.stream(inst.getAllLoadedClasses()).parallel().filter(c -> !c.isArray() && !c.isPrimitive() && !asleep(c)).forEach(c -> { // was noch nie lief, hat auch keine Notizen
					count.incrementAndGet();
					try {
						for (Method m : c.getDeclaredMethods()) {
							clear.invoke(boxed, m);
						}
						for (java.lang.reflect.Constructor<?> k : c.getDeclaredConstructors()) {
							clear.invoke(boxed, k);
						}
					} catch (LinkageError | ReflectiveOperationException | RuntimeException e) {
						// verweist auf etwas, das es hier nicht gibt
					}
				});
				took[2] = count.get();
			} finally {
				cleaner.getMethod("unlockCompilation").invoke(boxed);
				took[1] = (System.nanoTime() - t) / 1_000_000;
			}
		}
	}

	// ---------- Einbauen ----------

	/** Eine Klasse, die schon laeuft und umgebaut wird. */
	private static final class Work {
		Class<?> type;
		byte[] old, now;
		boolean statics, fields;
		final List<Call> calls = new ArrayList<>();
	}

	/** Etwas, das eine Mod am Ende eines Konstruktors tut; fuer schon fertige Objekte wird es nachgeholt. */
	private record Call(String name, String desc) {}

	/** Mixin nimmt jede Datei nur einmal an; fuer einen zweiten Versuch merken wir uns die fertig gelesenen. */
	private static final Map<String, Object> KNOWN = new HashMap<>();

	/**
	 * Die Mods sind schon beim Loader angemeldet, ihre Starter liefen noch nicht. Nur im Render-Thread und nur, wenn keine Welt offen ist.
	 */
	static void build(List<ModContainer> mods) throws Throwable {
		long t0 = System.nanoTime(), ta, tb, t1, t2;
		Instrumentation inst = tool();
		REPEAT.clear();
		ClassLoader game = HotwireLive.class.getClassLoader();
		Set<String> targets = new HashSet<>(widen(mods));
		Map<String, ModContainer> configs = new LinkedHashMap<>();
		Map<String, Set<String>> who = new HashMap<>(); // umgebaute Klasse -> Mods
		for (ModContainer m : mods) {
			((LoaderModMetadata) m.getMetadata()).getMixinConfigs(net.fabricmc.api.EnvType.CLIENT).forEach(c -> configs.putIfAbsent(c, m));
		}
		IMixinTransformer mixin = (IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
		Object processor = byType(mixin, "MixinProcessor");
		@SuppressWarnings("unchecked") List<Object> active = (List<Object>) field(processor.getClass(), "configs").get(processor);
		List<Object> before = new ArrayList<>(active), after = before;
		List<Work> work = new ArrayList<>();
		Map<Class<?>, List<Object>> found;
		try {
			if (!configs.isEmpty()) {
				configs.keySet().stream().filter(c -> !KNOWN.containsKey(c)).forEach(Mixins::addConfiguration);
				for (Config c : Mixins.getConfigs()) {
					ModContainer m = configs.get(c.getName());
					if (m != null) {
						decorate(c.getConfig(), m);
						field(c.getConfig().getClass(), "required").setBoolean(c.getConfig(), false); // sonst lehnt Mixin laufende Klassen ab
					}
				}
				Method select = processor.getClass().getDeclaredMethod("select", MixinEnvironment.class);
				select.setAccessible(true);
				select.invoke(processor, MixinEnvironment.getCurrentEnvironment());
				for (String c : configs.keySet()) {
					Object k = KNOWN.get(c);
					if (k != null && !active.contains(k)) {
						active.add(k);
					}
				}
				after = new ArrayList<>(active);
				for (Object c : after) {
					if (!before.contains(c)) {
						KNOWN.put(((IMixinConfig) c).getName(), c);
						ModContainer m = configs.get(((IMixinConfig) c).getName());
						((IMixinConfig) c).getTargets().forEach(t -> {
							targets.add(t.replace('/', '.'));
							if (m != null) {
								who.computeIfAbsent(t.replace('/', '.'), k -> new HashSet<>()).add(m.getMetadata().getId());
							}
						});
						field(c.getClass(), "required").setBoolean(c, true); // ab jetzt soll jeder Fehler auffallen
					}
				}
			}
			for (Class<?> c : inst.getAllLoadedClasses()) {
				if (c.getClassLoader() == game && targets.contains(c.getName())) {
					Work w = new Work();
					w.type = c;
					work.add(w);
				}
			}
			Map<String, byte[]> raw = new HashMap<>();
			for (Work w : work) {
				raw.put(w.type.getName(), FabricLauncherBase.getLauncher().getClassByteArray(w.type.getName(), true));
			}
			set(active, before);
			for (Work w : work) {
				w.old = mixin.transformClassBytes(w.type.getName(), w.type.getName(), raw.get(w.type.getName()));
			}
			set(active, after);
			for (Work w : work) {
				w.now = mixin.transformClassBytes(w.type.getName(), w.type.getName(), raw.get(w.type.getName()));
				try {
					later(w);
				} catch (Hotwire.Problem e) {
					Set<String> l = who.getOrDefault(w.type.getName(), Set.of());
					e.mod = l.size() == 1 ? l.iterator().next() : null;
					throw e;
				}
			}
			tb = System.nanoTime();
			found = search(work, mods);
			ta = System.nanoTime();
			swap(inst, work, false);
		} catch (Throwable e) {
			set(active, before); // kuenftige Klassen ohne die neue Mod
			throw e instanceof InvocationTargetException i && i.getCause() != null ? i.getCause() : e;
		}
		t1 = System.nanoTime();
		try {
			fill(inst, work, found);
		} catch (Throwable e) {
			set(active, before);
			swap(inst, work, true);
			throw e;
		}
		t2 = System.nanoTime();
		JenoXxClient.LOGGER.info("Hotwire rebuilt {} classes for {} in {} + {} + {} + {} ms (swap {}, clean {} in {} classes)", work.size(), mods.stream().map(m -> m.getMetadata().getId()).toList(), (tb - t0) / 1_000_000, (ta - tb) / 1_000_000, (t1 - ta) / 1_000_000, (t2 - t1) / 1_000_000, took[0], took[1], took[2]);
	}

	/** Eine Mod, die doch nicht startet, wieder aus Minecraft herausnehmen; die anderen bleiben drin. */
	static void undo(List<ModContainer> mods) throws Throwable {
		Set<String> names = new HashSet<>(), targets = new HashSet<>();
		mods.forEach(m -> names.addAll(((LoaderModMetadata) m.getMetadata()).getMixinConfigs(net.fabricmc.api.EnvType.CLIENT)));
		IMixinTransformer mixin = (IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
		Object processor = byType(mixin, "MixinProcessor");
		@SuppressWarnings("unchecked") List<Object> active = (List<Object>) field(processor.getClass(), "configs").get(processor);
		for (Object c : List.copyOf(active)) {
			if (names.contains(((IMixinConfig) c).getName())) {
				active.remove(c);
				((IMixinConfig) c).getTargets().forEach(t -> targets.add(t.replace('/', '.')));
			}
		}
		if (targets.isEmpty()) {
			return;
		}
		Instrumentation inst = tool();
		List<Work> work = new ArrayList<>();
		for (Class<?> c : inst.getAllLoadedClasses()) {
			if (c.getClassLoader() == HotwireLive.class.getClassLoader() && targets.contains(c.getName())) {
				Work w = new Work();
				w.type = c;
				w.now = mixin.transformClassBytes(c.getName(), c.getName(), FabricLauncherBase.getLauncher().getClassByteArray(c.getName(), true));
				work.add(w);
			}
		}
		swap(inst, work, false);
		JenoXxClient.LOGGER.info("Hotwire took {} out of {} classes again", names, work.size());
	}

	private static void set(List<Object> l, List<Object> to) {
		l.clear();
		l.addAll(to);
	}

	/** Access Widener der neuen Mods lesen; der Loader kann das nur fuer seine ganze Liste, darum sieht er kurz nur die neuen. */
	private static Set<String> widen(List<ModContainer> mods) throws Exception {
		Object loader = FabricLoader.getInstance();
		if (mods.stream().allMatch(m -> tweaker(m) == null)) {
			return Set.of();
		}
		Object rules = null;
		Method read = null;
		for (Method m : loader.getClass().getDeclaredMethods()) {
			if (m.getParameterCount() == 0 && (m.getName().equals("getClassTweaker") || m.getName().equals("getAccessWidener"))) {
				rules = m.invoke(loader);
			} else if (m.getParameterCount() == 0 && (m.getName().equals("loadClassTweakers") || m.getName().equals("loadAccessWideners"))) {
				read = m;
			}
		}
		Method targets = rules.getClass().getMethod("getTargets");
		targets.setAccessible(true);
		Set<String> old = new HashSet<>();
		((Collection<?>) targets.invoke(rules)).forEach(t -> old.add(String.valueOf(t).replace('/', '.')));
		Field list = field(loader.getClass(), "mods");
		Object all = list.get(loader);
		list.set(loader, new ArrayList<>(mods));
		try {
			read.setAccessible(true);
			read.invoke(loader);
		} finally {
			list.set(loader, all);
		}
		// auch schon bekannte Klassen koennen neue Regeln bekommen haben: alle nehmen, die in den neuen Dateien stehen
		Set<String> out = new HashSet<>();
		for (ModContainer m : mods) {
			String f = tweaker(m);
			Path p = f == null ? null : m.findPath(f).orElse(null);
			if (p != null) {
				for (String line : Files.readAllLines(p)) {
					String[] s = line.strip().split("\\s+");
					if (s.length >= 3 && !line.startsWith("#") && !s[0].equalsIgnoreCase("accessWidener") && !s[0].equalsIgnoreCase("classTweaker")) {
						out.add((s[0].endsWith("inject-interface") ? s[1] : s[2]).replace('/', '.'));
					}
				}
			}
		}
		((Collection<?>) targets.invoke(rules)).forEach(t -> {
			String n = String.valueOf(t).replace('/', '.');
			if (!old.contains(n)) {
				out.add(n);
			}
		});
		return out;
	}

	static String tweaker(ModContainer m) {
		for (String n : new String[] {"getClassTweaker", "getAccessWidener"}) {
			try {
				return (String) LoaderModMetadata.class.getMethod(n).invoke(m.getMetadata());
			} catch (ReflectiveOperationException e) {
				// heisst je nach Loader anders
			}
		}
		return null;
	}

	/** Wie beim normalen Start: zu welcher Mod gehoert die Datei, und fuer welches Mixin wurde sie gebaut. */
	private static void decorate(IMixinConfig c, ModContainer m) {
		c.decorate(FabricUtil.KEY_MOD_ID, m.getMetadata().getId());
		try {
			Method f = Class.forName("net.fabricmc.loader.impl.launch.FabricMixinBootstrap$MixinConfigDecorator").getDeclaredMethod("getMixinCompat", m.getClass());
			f.setAccessible(true);
			c.decorate(FabricUtil.KEY_COMPATIBILITY, f.invoke(null, m));
		} catch (ReflectiveOperationException | RuntimeException e) {
			JenoXxClient.LOGGER.debug("Hotwire compat", e);
		}
	}

	// ---------- Neue Felder fuellen ----------

	/**
	 * Mixin legt neue Felder an und fuellt sie im Konstruktor. Der lief bei laufenden Klassen aber laengst, darum bekommt die Klasse eine
	 * zusaetzliche Methode, die nur diese Zeilen noch einmal enthaelt.
	 */
	private static void later(Work w) throws Exception {
		ClassNode old = read(w.old), now = read(w.now);
		if ((now.access & Opcodes.ACC_INTERFACE) != 0) {
			return;
		}
		Set<String> had = new HashSet<>(), methods = new HashSet<>();
		old.fields.forEach(f -> had.add(f.name + f.desc));
		old.methods.forEach(m -> methods.add(m.name + m.desc));
		Set<String> statics = new HashSet<>(), fields = new HashSet<>();
		InsnList constants = new InsnList();
		for (FieldNode f : now.fields) {
			if (!had.contains(f.name + f.desc)) {
				boolean st = (f.access & Opcodes.ACC_STATIC) != 0;
				(st ? statics : fields).add(f.name + f.desc);
				f.access &= ~Opcodes.ACC_FINAL;
				if (st && f.value != null) {
					constants.add(new LdcInsnNode(f.value));
					constants.add(new FieldInsnNode(Opcodes.PUTSTATIC, now.name, f.name, f.desc));
				}
			}
		}
		MethodNode st = null, in = null;
		for (MethodNode m : List.copyOf(now.methods)) {
			if (m.name.equals("<clinit>") && !statics.isEmpty()) {
				st = copy(now, m, statics, STATICS, true);
			} else if (m.name.equals("<init>") && in == null && own(now, m)) {
				in = fields.isEmpty() ? null : copy(now, m, fields, FIELDS, false);
				handlers(now, m, methods, w);
			}
		}
		if (constants.size() > 0) {
			if (st == null) {
				st = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, STATICS, "()V", null, null);
				st.instructions.add(new InsnNode(Opcodes.RETURN));
				st.maxStack = 2;
			}
			st.instructions.insert(constants);
		}
		if (st != null) {
			now.methods.add(st);
			w.statics = true;
		}
		if (in != null) {
			now.methods.add(in);
			w.fields = true;
		}
		if (w.statics || w.fields || !statics.isEmpty() || !fields.isEmpty()) {
			ClassWriter cw = new ClassWriter(0);
			now.accept(cw);
			w.now = cw.toByteArray();
		}
	}

	private static ClassNode read(byte[] b) {
		ClassNode n = new ClassNode();
		new ClassReader(b).accept(n, ClassReader.EXPAND_FRAMES);
		return n;
	}

	/** Ruft dieser Konstruktor super(...) auf und nicht einen anderen der eigenen Klasse? */
	private static boolean own(ClassNode c, MethodNode m) {
		for (AbstractInsnNode i : m.instructions) {
			if (i instanceof MethodInsnNode k && k.name.equals("<init>")) {
				if (k.owner.equals(c.superName)) {
					return true;
				}
			}
		}
		return false;
	}

	/** Zeilen (Stapel leer bis Stapel leer) von m, in denen eines der neuen Felder vorkommt. */
	private static MethodNode copy(ClassNode c, MethodNode m, Set<String> wanted, String name, boolean st) throws Exception {
		List<List<AbstractInsnNode>> lines = lines(c, m);
		Type[] args = st ? new Type[0] : Type.getArgumentTypes(m.desc);
		List<AbstractInsnNode> take = new ArrayList<>();
		for (List<AbstractInsnNode> l : lines) {
			boolean mine = false, foreign = false;
			for (AbstractInsnNode i : l) {
				if (i instanceof FieldInsnNode f && f.owner.equals(c.name) && wanted.contains(f.name + f.desc)) {
					mine = true;
				} else if (i instanceof VarInsnNode v && (st || v.var != 0) || i instanceof IincInsnNode) {
					foreign = true;
				}
			}
			if (mine) {
				if (foreign) {
					throw new Hotwire.Problem("Needs a restart");
				}
				take.addAll(l);
			}
		}
		if (take.isEmpty()) {
			return null;
		}
		MethodNode n = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNTHETIC | (st ? Opcodes.ACC_STATIC : 0), name, st ? "()V" : m.desc, null, null);
		Map<LabelNode, LabelNode> labels = new HashMap<>();
		for (AbstractInsnNode i : m.instructions) {
			if (i instanceof LabelNode l) {
				labels.put(l, new LabelNode());
			}
		}
		List<Object> locals = new ArrayList<>();
		if (!st) {
			locals.add(c.name);
			for (Type t : args) {
				locals.add(switch (t.getSort()) {
					case Type.BOOLEAN, Type.BYTE, Type.CHAR, Type.SHORT, Type.INT -> Opcodes.INTEGER;
					case Type.FLOAT -> Opcodes.FLOAT;
					case Type.LONG -> Opcodes.LONG;
					case Type.DOUBLE -> Opcodes.DOUBLE;
					default -> t.getInternalName();
				});
			}
		}
		Set<LabelNode> placed = new HashSet<>();
		for (AbstractInsnNode i : take) {
			AbstractInsnNode k;
			if (i instanceof FrameNode f) {
				List<Object> stack = new ArrayList<>();
				if (f.stack != null) {
					f.stack.forEach(o -> stack.add(o instanceof LabelNode l ? labels.get(l) : o));
				}
				k = new FrameNode(Opcodes.F_NEW, locals.size(), locals.toArray(), stack.size(), stack.toArray());
			} else if (i instanceof LineNumberNode) {
				continue;
			} else {
				k = i.clone(labels);
			}
			n.instructions.add(k);
			if (i instanceof LabelNode l) {
				placed.add(l);
			}
		}
		for (AbstractInsnNode i : take) { // Sprung aus den kopierten Zeilen hinaus
			if (i instanceof org.objectweb.asm.tree.JumpInsnNode j && !placed.contains(j.label)) {
				throw new Hotwire.Problem("Needs a restart");
			}
		}
		n.instructions.add(new InsnNode(Opcodes.RETURN));
		n.maxStack = m.maxStack;
		n.maxLocals = Math.max(m.maxLocals, 1);
		return n;
	}

	private static List<List<AbstractInsnNode>> lines(ClassNode c, MethodNode m) throws Exception {
		Frame<BasicValue>[] frames = new Analyzer<>(new BasicInterpreter()).analyze(c.name, m);
		List<List<AbstractInsnNode>> out = new ArrayList<>();
		List<AbstractInsnNode> line = new ArrayList<>();
		for (int i = 0; i < frames.length; i++) {
			AbstractInsnNode n = m.instructions.get(i);
			if (frames[i] != null && frames[i].getStackSize() == 0 && line.stream().anyMatch(k -> k.getOpcode() >= 0)) {
				out.add(line);
				line = new ArrayList<>();
			}
			line.add(n);
		}
		out.add(line);
		return out;
	}

	/** Neue Aufrufe einer Mod im Konstruktor (Inject am Ende). */
	private static void handlers(ClassNode c, MethodNode m, Set<String> had, Work w) {
		for (AbstractInsnNode i : m.instructions) {
			if (i instanceof MethodInsnNode k && k.owner.equals(c.name) && !k.name.startsWith("<") && !had.contains(k.name + k.desc) && k.desc.contains("Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;")) {
				w.calls.add(new Call(k.name, k.desc));
			}
		}
	}

	/** Vor dem Umbau: welche fertigen Objekte brauchen etwas nachgeholt, und geht das ueberhaupt? */
	private static Map<Class<?>, List<Object>> search(List<Work> work, List<ModContainer> mods) throws Exception {
		Set<Class<?>> types = new HashSet<>();
		work.stream().filter(w -> w.fields || !w.calls.isEmpty()).forEach(w -> types.add(w.type));
		if (types.isEmpty()) {
			return Map.of();
		}
		Map<Class<?>, List<Object>> found = find(types);
		for (Work w : work) {
			List<Object> l = found.getOrDefault(w.type, List.of());
			if (l.size() != 1 || l.get(0) instanceof net.minecraft.world.entity.Entity || l.get(0) instanceof net.minecraft.world.inventory.AbstractContainerMenu
					|| l.get(0) instanceof net.minecraft.world.level.Level || l.get(0) instanceof net.minecraft.client.gui.screens.Screen) { // Reste der alten Welt
				continue;
			}
			for (Call c : w.calls) {
				Type[] t = Type.getArgumentTypes(c.desc);
				Class<?>[] k = new Class<?>[t.length];
				for (int i = 0; i < t.length; i++) {
					k[i] = t[i].getSort() == Type.OBJECT ? Class.forName(t[i].getClassName(), false, HotwireLive.class.getClassLoader()) : int.class;
				}
				if (args(k, l.get(0)) == null) {
					Hotwire.Problem e = new Hotwire.Problem("Needs a restart");
					e.mod = mods.stream().map(m -> m.getMetadata().getId()).filter(id -> c.name.contains("$" + id + "$")).findFirst().orElse(null);
					JenoXxClient.LOGGER.info("Hotwire cannot repeat {} of {}", c, w.type.getName());
					throw e;
				}
			}
		}
		return found;
	}

	private static void fill(Instrumentation inst, List<Work> work, Map<Class<?>, List<Object>> found) throws Throwable {
		Map<Class<?>, Work> wanted = new HashMap<>();
		for (Work w : work) {
			if (w.statics && initialized(inst, w.type)) {
				call(w.type.getDeclaredMethod(STATICS), null);
			}
			if (w.fields || !w.calls.isEmpty()) {
				wanted.put(w.type, w);
			}
		}
		for (Work w : wanted.values()) {
			List<Object> l = found.getOrDefault(w.type, List.of());
			if (w.fields) {
				Method m = method(w.type, FIELDS, null);
				Object[] none = new Object[m.getParameterCount()];
				for (int i = 0; i < none.length; i++) {
					none[i] = zero(m.getParameterTypes()[i]);
				}
				for (Object o : l) {
					call(m, o, none);
				}
			}
		}
		for (Work w : wanted.values()) {
			for (Call c : w.calls) {
				REPEAT.add(new Repeat(w.type, c, found.getOrDefault(w.type, List.of())));
			}
		}
	}

	private record Repeat(Class<?> type, Call call, List<Object> on) {}

	private static final List<Repeat> REPEAT = new ArrayList<>();

	/** Beim echten Start laufen diese Zeilen erst nach den Startern der Mods: also hier auch. */
	static void repeat(List<ModContainer> mods) throws Throwable {
		for (Repeat r : List.copyOf(REPEAT)) {
			if (r.call.name.indexOf('$') != r.call.name.lastIndexOf('$') && mods.stream().noneMatch(m -> r.call.name.contains("$" + m.getMetadata().getId() + "$"))
					&& FabricLoader.getInstance().getAllMods().stream().anyMatch(m -> r.call.name.contains("$" + m.getMetadata().getId() + "$"))) {
				continue; // gehoert einer anderen Mod
			}
			REPEAT.remove(r);
			Method m = method(r.type, r.call.name, r.call.desc);
			for (Object o : r.on) {
				Object[] args = args(m.getParameterTypes(), o);
				if (args == null) {
					break;
				}
				call(m, o, args);
			}
		}
	}

	private static Method method(Class<?> c, String name, String desc) throws NoSuchMethodException {
		for (Method m : c.getDeclaredMethods()) {
			if (m.getName().equals(name) && (desc == null || Type.getMethodDescriptor(m).equals(desc))) {
				m.setAccessible(true);
				return m;
			}
		}
		throw new NoSuchMethodException(name);
	}

	private static void call(Method m, Object o, Object... args) throws Throwable {
		m.setAccessible(true);
		try {
			m.invoke(Modifier.isStatic(m.getModifiers()) ? null : o, args);
		} catch (InvocationTargetException e) {
			throw e.getCause() == null ? e : e.getCause();
		}
	}

	private static Object zero(Class<?> t) {
		return t.isPrimitive() && t != void.class ? Array.get(Array.newInstance(t, 1), 0) : null;
	}

	/** Was der Konstruktor damals bekam, steht meist noch im Objekt. null = nicht herauszufinden. */
	private static Object[] args(Class<?>[] types, Object o) throws IllegalAccessException {
		Object[] out = new Object[types.length];
		for (int i = 0; i < out.length; i++) {
			Class<?> t = types[i];
			if (t == CallbackInfo.class) {
				out[i] = new CallbackInfo("<init>", false);
			} else if (t.isInstance(Minecraft.getInstance())) {
				out[i] = Minecraft.getInstance();
			} else if (t == net.minecraft.client.main.GameConfig.class) {
				out[i] = Hotwire.config;
			} else if (!t.isPrimitive()) {
				for (Class<?> c = o.getClass(); c != null && out[i] == null; c = c.getSuperclass()) {
					if (c.getClassLoader() != HotwireLive.class.getClassLoader()) {
						break;
					}
					for (Field f : c.getDeclaredFields()) {
						if (f.getType() == t && !Modifier.isStatic(f.getModifiers())) {
							f.setAccessible(true);
							out[i] = f.get(o);
							break;
						}
					}
				}
			}
		}
		for (int i = 0; i < out.length; i++) { // ein Zwischenwert des Konstruktors: steckt meist in einem der anderen (RenderBuffers.bufferSource)
			for (int k = 0; out[i] == null && k < out.length; k++) {
				if (out[k] == null || out[k].getClass().getClassLoader() != HotwireLive.class.getClassLoader()) {
					continue;
				}
				for (Field f : out[k].getClass().getDeclaredFields()) {
					if (f.getType() == types[i] && !Modifier.isStatic(f.getModifiers()) && f.trySetAccessible()) {
						out[i] = f.get(out[k]);
						break;
					}
				}
			}
			if (out[i] == null) {
				return null;
			}
		}
		return out;
	}

	/** Laeuft der statische Teil der Klasse schon? Wenn nicht, macht Java das spaeter selbst. */
	private static boolean initialized(Instrumentation inst, Class<?> c) throws Exception {
		if (ask == null) {
			inst.redefineModule(Object.class.getModule(), Set.of(), Map.of(), Map.of("jdk.internal.misc", Set.of(HotwireLive.class.getModule())), Set.of(), Map.of());
			Class<?> u = Class.forName("jdk.internal.misc.Unsafe");
			Method get = u.getMethod("getUnsafe"), a = u.getMethod("shouldBeInitialized", Class.class);
			get.setAccessible(true);
			a.setAccessible(true);
			unsafe = get.invoke(null);
			ask = a;
		}
		return !asleep(c);
	}

	private static boolean asleep(Class<?> c) {
		try {
			return (Boolean) ask.invoke(unsafe, c);
		} catch (ReflectiveOperationException e) {
			return true;
		}
	}

	/** Alle lebenden Objekte dieser Klassen: von Minecraft und den Registern aus durch alle Felder gehen. Ohne offene Welt geht das schnell. */
	private static Map<Class<?>, List<Object>> find(Set<Class<?>> types) throws Exception {
		Map<Class<?>, List<Object>> out = new HashMap<>();
		Map<Class<?>, Field[]> known = new HashMap<>();
		Map<Class<?>, Class<?>[]> hits = new HashMap<>();
		Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>(1 << 18));
		ArrayDeque<Object> todo = new ArrayDeque<>();
		ClassLoader game = HotwireLive.class.getClassLoader();
		push(todo, seen, Minecraft.getInstance());
		push(todo, seen, net.minecraft.core.registries.BuiltInRegistries.REGISTRY);
		while (!todo.isEmpty() && seen.size() < OBJECTS) {
			Object o = todo.poll();
			Class<?> c = o.getClass();
			if (c.isArray()) {
				if (!c.getComponentType().isPrimitive()) {
					for (Object e : (Object[]) o) {
						push(todo, seen, e);
					}
				}
				continue;
			}
			for (Class<?> h : hits.computeIfAbsent(c, k -> types.stream().filter(t -> t.isAssignableFrom(k)).toArray(Class[]::new))) {
				out.computeIfAbsent(h, k -> new ArrayList<>()).add(o);
			}
			try {
				if (o instanceof Map<?, ?> m) {
					m.forEach((k, v) -> {
						push(todo, seen, k);
						push(todo, seen, v);
					});
				} else if (o instanceof Collection<?> l) {
					l.forEach(e -> push(todo, seen, e));
				} else if (o instanceof Optional<?> p) {
					p.ifPresent(e -> push(todo, seen, e));
				} else if (o instanceof java.util.concurrent.atomic.AtomicReference<?> r) {
					push(todo, seen, r.get());
				}
			} catch (RuntimeException e) {
				// Liste, die man gerade nicht durchgehen kann
			}
			if (c.getClassLoader() == null || c.getClassLoader() == ClassLoader.getPlatformClassLoader()) {
				continue;
			}
			for (Field f : known.computeIfAbsent(c, HotwireLive::refs)) {
				push(todo, seen, f.get(o));
			}
		}
		return out;
	}

	private static void push(ArrayDeque<Object> todo, Set<Object> seen, Object o) {
		if (o != null && !(o instanceof String) && !(o instanceof Number) && !(o instanceof Class) && !(o instanceof Thread) && !(o instanceof ClassLoader) && !(o instanceof Enum) && seen.add(o)) {
			todo.add(o);
		}
	}

	private static Field[] refs(Class<?> type) {
		List<Field> l = new ArrayList<>();
		for (Class<?> c = type; c != null && c.getClassLoader() != null; c = c.getSuperclass()) {
			try {
				for (Field f : c.getDeclaredFields()) {
					if (!f.getType().isPrimitive() && !Modifier.isStatic(f.getModifiers()) && f.getType() != String.class && f.trySetAccessible()) {
						l.add(f);
					}
				}
			} catch (LinkageError e) {
				// verweist auf etwas, das es hier nicht gibt
			}
		}
		return l.toArray(new Field[0]);
	}

	// ---------- Helfer ----------

	static Field field(Class<?> owner, String name) throws NoSuchFieldException {
		for (Class<?> c = owner; c != null; c = c.getSuperclass()) {
			try {
				Field f = c.getDeclaredField(name);
				f.setAccessible(true);
				return f;
			} catch (NoSuchFieldException e) {
				// weiter oben suchen
			}
		}
		throw new NoSuchFieldException(owner.getName() + "." + name);
	}

	private static Object byType(Object o, String type) throws ReflectiveOperationException {
		for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
			for (Field f : c.getDeclaredFields()) {
				if (f.getType().getSimpleName().equals(type)) {
					f.setAccessible(true);
					return f.get(o);
				}
			}
		}
		throw new NoSuchFieldException(type);
	}
}
