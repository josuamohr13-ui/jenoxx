// Die Mac-App: Dock-Symbol, Menue und eigenes Fenster (WebKit gehoert zu macOS). Sie startet daneben den Launcher
// "JenoXxClient" und zeigt dessen Oberflaeche. Er schreibt dazu Zeilen in seine Ausgabe:
//   @jx open <adresse> <breite> <hoehe>     Fenster zeigen
//   @jx front                               Fenster nach vorn
// Endet der Launcher, endet auch die App. Befehle der Oberflaeche: siehe "Eigenes Fenster" in ui/index.html.
#import <Cocoa/Cocoa.h>
#import <WebKit/WebKit.h>

static NSString *const kBridge =
	@"(function(){var l=[];window.chrome=window.chrome||{};window.chrome.webview={"
	 "postMessage:function(m){window.webkit.messageHandlers.jx.postMessage(String(m))},"
	 "addEventListener:function(t,f){if(t==='message')l.push(f)}};"
	 "document.documentElement.classList.add('mac')})()";

static BOOL german(void) { return [NSLocale.preferredLanguages.firstObject hasPrefix:@"de"]; }
static NSString *say(NSString *de, NSString *en) { return german() ? de : en; }

@interface App : NSObject <NSApplicationDelegate, NSWindowDelegate, WKNavigationDelegate, WKUIDelegate, WKScriptMessageHandler, WKDownloadDelegate>
@property NSTask *child;
@property NSMutableData *rest;
@property NSWindow *win;
@property WKWebView *view;
@property NSString *url;   // Oberflaeche des Launchers
@property NSString *link;  // jenoxx://-Link, der noch wartet
@property NSSize size;
@property NSEvent *press;
@property int tries;
@end

@implementation App

- (NSString *)program { return [NSBundle.mainBundle.bundlePath stringByAppendingPathComponent:@"Contents/MacOS/JenoXxClient"]; }

- (void)applicationDidFinishLaunching:(NSNotification *)n {
	[self buildMenu];
	__weak App *me = self;
	[NSEvent addLocalMonitorForEventsMatchingMask:NSEventMaskLeftMouseDown handler:^NSEvent *(NSEvent *e) { me.press = e; return e; }];
	NSString *p = NSBundle.mainBundle.bundlePath;
	if ([p hasPrefix:@"/Volumes/"] || [p containsString:@"/AppTranslocation/"]) {
		NSAlert *a = [NSAlert new];
		a.messageText = say(@"Zieh JenoXx Client in den Ordner Programme", @"Drag JenoXx Client into your Applications folder");
		a.informativeText = say(@"Dann findest du ihn immer wieder und er kann sich selbst aktualisieren.", @"Then you can always find it and it can update itself.");
		[NSApp activateIgnoringOtherApps:YES];
		[a runModal];
	}
	// kurz warten: ein Link von der Website kommt gleich nach dem Start an
	[self performSelector:@selector(startChild) withObject:nil afterDelay:0.25];
}

- (void)startChild {
	NSTask *t = [NSTask new];
	t.executableURL = [NSURL fileURLWithPath:self.program];
	NSMutableArray *args = [NSMutableArray array];
	if ([NSProcessInfo.processInfo.arguments containsObject:@"-updated"]) [args addObject:@"-updated"];
	if (self.link) { [args addObjectsFromArray:@[ @"-web", self.link ]]; self.link = nil; }
	t.arguments = args;
	NSMutableDictionary *env = [NSProcessInfo.processInfo.environment mutableCopy];
	env[@"JENOXX_SHELL"] = @"1";
	t.environment = env;
	NSPipe *out = [NSPipe pipe];
	t.standardOutput = out;
	self.rest = [NSMutableData data];
	__weak App *me = self;
	out.fileHandleForReading.readabilityHandler = ^(NSFileHandle *h) {
		NSData *d = h.availableData;
		if (!d.length) { h.readabilityHandler = nil; return; }
		dispatch_async(dispatch_get_main_queue(), ^{ [me read:d]; });
	};
	t.terminationHandler = ^(NSTask *x) { dispatch_async(dispatch_get_main_queue(), ^{ exit(0); }); };
	NSError *err = nil;
	self.child = t;
	if (![t launchAndReturnError:&err]) {
		NSAlert *a = [NSAlert alertWithError:err];
		[a runModal];
		exit(1);
	}
}

- (void)read:(NSData *)d {
	[self.rest appendData:d];
	for (;;) {
		NSRange r = [self.rest rangeOfData:[NSData dataWithBytes:"\n" length:1] options:0 range:NSMakeRange(0, self.rest.length)];
		if (r.location == NSNotFound) return;
		NSString *l = [[NSString alloc] initWithData:[self.rest subdataWithRange:NSMakeRange(0, r.location)] encoding:NSUTF8StringEncoding];
		[self.rest replaceBytesInRange:NSMakeRange(0, r.location + 1) withBytes:NULL length:0];
		NSArray<NSString *> *f = [l componentsSeparatedByString:@" "];
		if (f.count < 2 || ![f[0] isEqualToString:@"@jx"]) continue;
		if ([f[1] isEqualToString:@"front"]) [self front];
		if (f.count == 5 && [f[1] isEqualToString:@"open"] && [f[2] hasPrefix:@"http://127.0.0.1:"]) {
			self.url = f[2];
			self.size = NSMakeSize(f[3].doubleValue, f[4].doubleValue);
			[self open];
			if (self.link) { [self hand:self.link]; self.link = nil; }
		}
	}
}

// ---------- Links jenoxx://... von der Website ----------

- (void)application:(NSApplication *)a openURLs:(NSArray<NSURL *> *)urls {
	for (NSURL *u in urls) {
		if (![u.scheme isEqualToString:@"jenoxx"]) continue;
		if (self.child && self.url) [self hand:u.absoluteString]; else self.link = u.absoluteString;
	}
}

- (void)hand:(NSString *)link { // der laufende Launcher bekommt ihn ueber einen zweiten, kurzen Aufruf
	NSTask *t = [NSTask new];
	t.executableURL = [NSURL fileURLWithPath:self.program];
	t.arguments = @[ @"-web", link ];
	[t launchAndReturnError:nil];
}

// ---------- Fenster ----------

- (void)open {
	if (self.win) { [self front]; return; }
	NSRect r = NSMakeRect(0, 0, self.size.width, self.size.height);
	NSWindow *w = [[NSWindow alloc] initWithContentRect:r
		styleMask:NSWindowStyleMaskTitled | NSWindowStyleMaskClosable | NSWindowStyleMaskMiniaturizable | NSWindowStyleMaskResizable | NSWindowStyleMaskFullSizeContentView
		backing:NSBackingStoreBuffered defer:NO];
	w.releasedWhenClosed = NO;
	w.title = @"JenoXx Client";
	w.titleVisibility = NSWindowTitleHidden;
	w.titlebarAppearsTransparent = YES;
	w.minSize = NSMakeSize(860, 540);
	w.backgroundColor = [NSColor colorWithSRGBRed:0.043 green:0.043 blue:0.051 alpha:1];
	w.collectionBehavior = NSWindowCollectionBehaviorFullScreenPrimary;
	w.delegate = self;

	WKWebViewConfiguration *c = [WKWebViewConfiguration new];
	[c.userContentController addUserScript:[[WKUserScript alloc] initWithSource:kBridge injectionTime:WKUserScriptInjectionTimeAtDocumentStart forMainFrameOnly:YES]];
	[c.userContentController addScriptMessageHandler:self name:@"jx"];
	c.mediaTypesRequiringUserActionForPlayback = WKAudiovisualMediaTypeNone;
	if (@available(macOS 12.3, *)) c.preferences.elementFullscreenEnabled = YES;
	WKWebView *v = [[WKWebView alloc] initWithFrame:r configuration:c];
	v.navigationDelegate = self;
	v.UIDelegate = self;
	v.autoresizingMask = NSViewWidthSizable | NSViewHeightSizable;
	[v setValue:@NO forKey:@"drawsBackground"];
	w.contentView = v;
	self.win = w;
	self.view = v;
	[w center];
	[w setFrameAutosaveName:@"JenoXxMain"];
	[self hideBar];
	self.tries = 0;
	[self load];
	[NSApp setActivationPolicy:NSApplicationActivationPolicyRegular];
	[self front];
}

- (void)load { [self.view loadRequest:[NSURLRequest requestWithURL:[NSURL URLWithString:self.url]]]; }

// Die Titelleiste wuerde Klicks auf unsere obersten Knoepfe abfangen. Rot, Gelb und Gruen zeichnet die Oberflaeche.
- (void)hideBar { [self.win standardWindowButton:NSWindowCloseButton].superview.superview.hidden = YES; }
- (void)windowDidExitFullScreen:(NSNotification *)n { [self hideBar]; }
- (void)windowDidBecomeKey:(NSNotification *)n { [self hideBar]; }

- (void)front {
	if (!self.win) return;
	if (self.win.miniaturized) [self.win deminiaturize:nil];
	[self.win makeKeyAndOrderFront:nil];
	[self.win makeFirstResponder:self.view];
	[NSApp activateIgnoringOtherApps:YES];
}

// Ohne Fenster laeuft der Launcher weiter, solange Minecraft offen ist (Spielzeit, Cloud); dann ohne Dock-Symbol.
- (void)windowWillClose:(NSNotification *)n {
	WKWebView *v = self.view;
	self.view = nil;
	self.win = nil;
	[v.configuration.userContentController removeScriptMessageHandlerForName:@"jx"];
	v.navigationDelegate = nil;
	v.UIDelegate = nil;
	[v loadHTMLString:@"" baseURL:nil];
	[NSApp setActivationPolicy:NSApplicationActivationPolicyAccessory];
}

- (BOOL)applicationShouldHandleReopen:(NSApplication *)a hasVisibleWindows:(BOOL)v {
	if (self.url) [self open];
	return NO;
}

- (BOOL)applicationShouldTerminateAfterLastWindowClosed:(NSApplication *)a { return NO; }
- (BOOL)applicationSupportsSecureRestorableState:(NSApplication *)a { return YES; }

- (NSApplicationTerminateReply)applicationShouldTerminate:(NSApplication *)a {
	NSAppleEventDescriptor *e = NSAppleEventManager.sharedAppleEventManager.currentAppleEvent;
	BOOL system = e && [e attributeDescriptorForKeyword:kAEQuitReason] != nil; // Abmelden, Neustart
	if (system || !self.win) return NSTerminateNow;
	[self.win close]; // der Launcher beendet sich gleich selbst, dann endet auch die App
	return NSTerminateCancel;
}

- (void)userContentController:(WKUserContentController *)c didReceiveScriptMessage:(WKScriptMessage *)m {
	if (![m.body isKindOfClass:NSString.class] || !self.win) return;
	NSString *s = m.body;
	if ([s isEqualToString:@"drag"] && self.press && (NSEvent.pressedMouseButtons & 1)) [self.win performWindowDragWithEvent:self.press];
	else if ([s isEqualToString:@"min"]) [self.win miniaturize:nil];
	else if ([s isEqualToString:@"max"]) [self.win zoom:nil];
	else if ([s isEqualToString:@"full"]) [self.win toggleFullScreen:nil];
	else if ([s isEqualToString:@"close"]) [self.win close];
}

// ---------- Seite ----------

- (void)webView:(WKWebView *)v decidePolicyForNavigationAction:(WKNavigationAction *)a decisionHandler:(void (^)(WKNavigationActionPolicy))done {
	NSURL *u = a.request.URL;
	NSString *s = u.absoluteString;
	if (@available(macOS 11.3, *)) if (a.shouldPerformDownload) { done(WKNavigationActionPolicyDownload); return; }
	if ([s hasPrefix:self.url] || [s hasPrefix:@"about:"] || [s hasPrefix:@"blob:"]) { done(WKNavigationActionPolicyAllow); return; }
	if ([u.scheme isEqualToString:@"https"]) [NSWorkspace.sharedWorkspace openURL:u];
	done(WKNavigationActionPolicyCancel);
}

- (WKWebView *)webView:(WKWebView *)v createWebViewWithConfiguration:(WKWebViewConfiguration *)c forNavigationAction:(WKNavigationAction *)a windowFeatures:(WKWindowFeatures *)f {
	if ([a.request.URL.scheme isEqualToString:@"https"]) [NSWorkspace.sharedWorkspace openURL:a.request.URL];
	return nil;
}

- (void)webView:(WKWebView *)v didFailProvisionalNavigation:(WKNavigation *)n withError:(NSError *)e {
	if (v == self.view && self.tries++ < 5) [self performSelector:@selector(load) withObject:nil afterDelay:0.5];
}

- (void)webViewWebContentProcessDidTerminate:(WKWebView *)v { if (v == self.view) [self load]; }

- (void)webView:(WKWebView *)v runOpenPanelWithParameters:(WKOpenPanelParameters *)p initiatedByFrame:(WKFrameInfo *)f completionHandler:(void (^)(NSArray<NSURL *> *))done {
	NSOpenPanel *o = [NSOpenPanel openPanel];
	o.allowsMultipleSelection = p.allowsMultipleSelection;
	o.canChooseDirectories = p.allowsDirectories;
	[o beginSheetModalForWindow:self.win completionHandler:^(NSModalResponse r) { done(r == NSModalResponseOK ? o.URLs : nil); }];
}

- (void)webView:(WKWebView *)v navigationAction:(WKNavigationAction *)a didBecomeDownload:(WKDownload *)d API_AVAILABLE(macos(11.3)) { d.delegate = self; }

- (void)download:(WKDownload *)d decideDestinationUsingResponse:(NSURLResponse *)r suggestedFilename:(NSString *)name completionHandler:(void (^)(NSURL *))done API_AVAILABLE(macos(11.3)) {
	NSURL *dir = [NSFileManager.defaultManager URLsForDirectory:NSDownloadsDirectory inDomains:NSUserDomainMask].firstObject;
	name = name.lastPathComponent;
	NSURL *u = [dir URLByAppendingPathComponent:name];
	for (int i = 2; [NSFileManager.defaultManager fileExistsAtPath:u.path]; i++)
		u = [dir URLByAppendingPathComponent:[NSString stringWithFormat:@"%@ %d.%@", name.stringByDeletingPathExtension, i, name.pathExtension]];
	done(u);
}

// ---------- Menue ---------- (ohne "Bearbeiten" gaebe es kein Cmd+C und Cmd+V)

- (void)buildMenu {
	NSMenu *bar = [NSMenu new];
	NSMenu *(^add)(NSString *) = ^NSMenu *(NSString *title) {
		NSMenuItem *i = [NSMenuItem new];
		i.submenu = [[NSMenu alloc] initWithTitle:title];
		[bar addItem:i];
		return i.submenu;
	};
	NSMenu *m = add(@"JenoXx Client");
	[m addItemWithTitle:say(@"Über JenoXx Client", @"About JenoXx Client") action:@selector(orderFrontStandardAboutPanel:) keyEquivalent:@""];
	[m addItem:NSMenuItem.separatorItem];
	[m addItemWithTitle:say(@"JenoXx Client ausblenden", @"Hide JenoXx Client") action:@selector(hide:) keyEquivalent:@"h"];
	[m addItemWithTitle:say(@"Alle einblenden", @"Show All") action:@selector(unhideAllApplications:) keyEquivalent:@""];
	[m addItem:NSMenuItem.separatorItem];
	[m addItemWithTitle:say(@"JenoXx Client beenden", @"Quit JenoXx Client") action:@selector(terminate:) keyEquivalent:@"q"];
	m = add(say(@"Bearbeiten", @"Edit"));
	[m addItemWithTitle:say(@"Widerrufen", @"Undo") action:@selector(undo:) keyEquivalent:@"z"];
	[m addItemWithTitle:say(@"Wiederholen", @"Redo") action:@selector(redo:) keyEquivalent:@"Z"];
	[m addItem:NSMenuItem.separatorItem];
	[m addItemWithTitle:say(@"Ausschneiden", @"Cut") action:@selector(cut:) keyEquivalent:@"x"];
	[m addItemWithTitle:say(@"Kopieren", @"Copy") action:@selector(copy:) keyEquivalent:@"c"];
	[m addItemWithTitle:say(@"Einsetzen", @"Paste") action:@selector(paste:) keyEquivalent:@"v"];
	[m addItemWithTitle:say(@"Alles auswählen", @"Select All") action:@selector(selectAll:) keyEquivalent:@"a"];
	m = add(say(@"Fenster", @"Window"));
	[m addItemWithTitle:say(@"Im Dock ablegen", @"Minimize") action:@selector(miniaturize:) keyEquivalent:@"m"];
	[m addItemWithTitle:say(@"Schließen", @"Close") action:@selector(close) keyEquivalent:@"w"];
	NSMenuItem *full = [m addItemWithTitle:say(@"Vollbild", @"Full Screen") action:@selector(toggleFullScreen:) keyEquivalent:@"f"];
	full.keyEquivalentModifierMask = NSEventModifierFlagCommand | NSEventModifierFlagControl;
	NSApp.windowsMenu = m;
	NSApp.mainMenu = bar;
}

@end

int main(void) {
	@autoreleasepool {
		NSApplication *a = NSApplication.sharedApplication;
		static App *d;
		d = [App new];
		a.delegate = d;
		[a run];
	}
	return 0;
}
