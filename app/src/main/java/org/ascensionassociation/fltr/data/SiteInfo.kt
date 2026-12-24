package org.ascensionassociation.fltr.data

/**
 * What a site is for, in a few words, for the names people don't recognize:
 * mostly servers apps and pages use behind the scenes. Kept in the app, so
 * nobody else learns which sites a family uses. Null for one it doesn't know.
 */
fun siteInfo(site: String): String? {
    var name = site.trim().trimEnd('.').lowercase()
    if (isAddress(name)) return "A server reached by its address, without a name"
    while ('.' in name) {
        SITES[name]?.let { return it }
        name = name.substringAfter('.')
    }
    return null
}

private fun isAddress(s: String) = ':' in s || Regex("""\d{1,3}(\.\d{1,3}){3}""").matches(s)

/** "what: domain domain ..." lines, by registrable domain. */
private val SITES: Map<String, String> = """
Google: pictures, such as YouTube thumbnails and profile photos: ggpht.com ytimg.com
Google: pictures and files for its apps and sites: googleusercontent.com
Google: fonts, scripts and pictures for many websites: gstatic.com
Google: services many apps are built on: googleapis.com
Google: app and Chrome downloads and updates: gvt1.com gvt2.com gvt3.com
Google: YouTube video: googlevideo.com
Google: YouTube's servers for apps: youtubei.googleapis.com
Google: YouTube links and embedded videos: youtu.be youtube-nocookie.com
Google: Android phone services: android.com
Google: ads: doubleclick.net googlesyndication.com googleadservices.com admob.com 2mdn.net
Google: counts visits to websites and use of apps: google-analytics.com googletagmanager.com app-measurement.com
Google: reports app crashes to the app's maker: crashlytics.com
Google: lets apps store data and send messages: firebaseio.com firebaseapp.com
Google: security certificates: pki.goog
Google: short links: goo.gl
Google: the code behind the Chrome browser: chromium.org
Apple: iCloud backup, photos and sync: icloud.com icloud-content.com apple-cloudkit.com
Apple: App Store, music and update downloads: mzstatic.com aaplimg.com cdn-apple.com
Apple: services for iPhones, iPads and Macs: apple.com
Apple: private address service for Safari and Mail: apple-relay.com
Microsoft: Windows updates: windowsupdate.com
Microsoft: Windows, Office and other services: microsoft.com windows.com windows.net microsoftonline.com live.com msftauth.net msauth.net
Microsoft: checks whether a Windows PC is online: msftconnecttest.com msftncsi.com
Microsoft: Edge browser and MSN news: msedge.net msn.com
Microsoft: Outlook email and Office apps: office.com office.net office365.com outlook.com
Microsoft: OneDrive and SharePoint files: sharepoint.com onedrive.com 1drv.com
Microsoft: Teams and Skype: skype.com teams.microsoft.com
Microsoft: Azure, which runs many companies' apps and sites: azure.com azureedge.net azurewebsites.net trafficmanager.net azurefd.net
Microsoft: counts visits to websites: clarity.ms
Microsoft: Bing search and maps: bing.com bing.net
Microsoft: Xbox games and accounts: xboxlive.com xbox.com
Microsoft: Minecraft: minecraft.net mojang.com minecraftservices.com
Microsoft: Visual Studio Code, for programming: visualstudio.com vscode-cdn.net
Amazon: AWS, which runs many companies' apps and sites: amazonaws.com awsglobalaccelerator.com
Amazon: AWS's delivery network for many companies' files: cloudfront.net
Amazon: store pictures and pages: media-amazon.com ssl-images-amazon.com images-amazon.com
Amazon: Alexa, Fire TV and Echo devices: amazonalexa.com amazonvideo.com a2z.com
Amazon: Prime Video: primevideo.com aiv-cdn.net aiv-delivery.net
Amazon: ads: amazon-adsystem.com
Amazon: Twitch live video: twitch.tv ttvnw.net jtvnw.net
Cloudflare: delivers and protects many websites: cloudflare.com cloudflare.net cloudflareinsights.com cdnjs.com
Cloudflare: encrypted site lookups: cloudflare-dns.com one.one.one.one
Akamai: delivers files for many companies: akamai.net akamaiedge.net akamaized.net akamaihd.net edgekey.net edgesuite.net akadns.net akam.net
Fastly: delivers files for many companies: fastly.net fastlylb.net fastly-edge.com
Edgio: delivers files for many companies: edgecastcdn.net llnwd.net
Bunny: delivers files for many websites: b-cdn.net bunny.net
Delivers free code used by many websites: jsdelivr.net unpkg.com jquery.com bootstrapcdn.com
Meta: Facebook and Instagram pictures and video: fbcdn.net cdninstagram.com
Meta: Facebook: facebook.com facebook.net fb.com
Meta: Instagram: instagram.com
Meta: WhatsApp messages and calls: whatsapp.net whatsapp.com
Meta: Quest headsets: oculus.com oculuscdn.com meta.com
TikTok: videos and app services: tiktok.com tiktokcdn.com tiktokcdn-us.com tiktokv.com tiktokv.us ttwstatic.com
ByteDance: the company behind TikTok and CapCut: byteoversea.com ibytedtos.com ibyteimg.com bytefcdn-oversea.com capcut.com
Snapchat: snapchat.com sc-cdn.net snap.com
Discord: chat, voice and shared files: discord.com discord.gg discordapp.com discordapp.net discord.media
Reddit: reddit.com redd.it redditmedia.com redditstatic.com
X (Twitter): x.com twitter.com twimg.com t.co
Pinterest: pinterest.com pinimg.com
Telegram: messages: telegram.org t.me
Signal: private messages and calls: signal.org
Zoom: video meetings: zoom.us zoom.com
Slack: work chat: slack.com slack-edge.com
Roblox: games and what players make: roblox.com rbxcdn.com
Epic Games: Fortnite and the Epic store: epicgames.com epicgames.dev unrealengine.com fortnite.com
Steam: PC games store and downloads: steampowered.com steamcommunity.com steamstatic.com steamcontent.com steamserver.net
Electronic Arts: games: ea.com
Riot Games: League of Legends and Valorant: riotgames.com riotcdn.net
Blizzard: Overwatch, World of Warcraft and other games: battle.net blizzard.com
PlayStation: playstation.net playstation.com sonyentertainmentnetwork.com
Nintendo: Switch games, updates and accounts: nintendo.net nintendo.com
Supercell: Clash Royale and Brawl Stars: supercell.com supercell.net
Unity: runs many mobile games, and their ads: unity3d.com
Counts how mobile apps and games are used: gameanalytics.com
Netflix: netflix.com nflxvideo.net nflximg.net nflxext.com nflxso.net
Disney+: disneyplus.com disney-plus.net dssott.com bamgrid.com
Hulu: hulu.com hulustream.com
Spotify: music and podcasts: spotify.com scdn.co spotifycdn.com
SoundCloud: music: soundcloud.com sndcdn.com
Roku: streaming players and TVs: roku.com
Vimeo: video on many websites: vimeo.com vimeocdn.com
Samsung: phone, TV and appliance services: samsung.com samsungcloud.com samsungosp.com samsungapps.com samsungqbe.com samsungdm.com samsungcloudsolution.com
LG: TV services: lgtvsdp.com lgappstv.com lgsmartad.com
Xiaomi: phone services: miui.com xiaomi.com
Huion: drawing tablets and pen displays: huion.cn huion.com
Wacom: drawing tablets and pens: wacom.com
XP-Pen: drawing tablets and pen displays: xp-pen.com
Logitech: mice, keyboards and cameras: logitech.com logi.com
Corsair: gaming keyboards, mice and headsets: corsair.com
Razer: gaming mice, keyboards and laptops: razer.com razerzone.com
NVIDIA: graphics cards, drivers and game streaming: nvidia.com geforce.com nvidiagrid.net
Intel: PC chips and drivers: intel.com
AMD: PC chips and graphics cards: amd.com
HP: printers and PCs: hp.com hpsmart.com
Epson: printers and scanners: epson.com epsonconnect.com
Canon: printers and cameras: canon.com
Brother: printers: brother.com
Dell: PCs: dell.com
Lenovo: PCs and tablets: lenovo.com
Sonos: speakers: sonos.com
Ring: doorbells and cameras: ring.com
Tuya: runs many brands' smart plugs, bulbs and cameras: tuyaus.com tuya.com tuyacn.com tuyaeu.com
Adobe: Photoshop, PDF and other creative apps: adobe.com adobe.io adobelogin.com adobedtm.com
Adobe: fonts for websites: typekit.net
Adobe: counts visits to websites: omtrdc.net demdex.net
Autodesk: 3D design software: autodesk.com
Blender: free 3D art and animation software: blender.org
Krita: free drawing and painting software: krita.org
Clip Studio Paint: drawing and comics software: clip-studio.com
Canva: design and presentations: canva.com
Figma: design software: figma.com
DeviantArt: a community for sharing art: deviantart.com deviantart.net wixmp.com
Pixiv: a Japanese community for sharing art: pixiv.net pximg.net
Scratch: programming for children: scratch.mit.edu
GitHub: where programmers share code: github.com githubusercontent.com githubassets.com github.io
Python packages, for programming: pypi.org pythonhosted.org
JavaScript packages, for programming: npmjs.org npmjs.com
OpenAI: ChatGPT: openai.com chatgpt.com oaistatic.com oaiusercontent.com
Anthropic: Claude: anthropic.com claude.ai claudeusercontent.com
Character.AI: chatting with AI characters: character.ai
Grammarly: checks spelling and writing: grammarly.com grammarly.io
Dropbox: file storage and sharing: dropbox.com dropboxapi.com dropboxstatic.com dropboxusercontent.com
Wikipedia: the encyclopedia, and its pictures: wikipedia.org wikimedia.org
Fandom: fan pages for games, shows and books: fandom.com wikia.com nocookie.net
Khan Academy: free lessons: khanacademy.org kastatic.org
Instructure: Canvas, used by many schools: instructure.com
Quizlet: study cards: quizlet.com
Duolingo: language lessons: duolingo.com
Mozilla: the Firefox browser: mozilla.org mozilla.com mozilla.net firefox.com
Imgur: shared pictures: imgur.com
Giphy: animated pictures in messages: giphy.com
Tenor: animated pictures in messages: tenor.com tenor.co
WordPress: runs many websites and blogs: wordpress.com wp.com
Gravatar: profile pictures on many websites: gravatar.com
Shopify: runs many online stores: shopify.com shopifycdn.com shopifysvc.com
PayPal: payments: paypal.com paypalobjects.com
Stripe: card payments for many websites: stripe.com stripe.network
Sends notifications for many apps and websites: onesignal.com
Reports app and website errors to their makers: sentry.io bugsnag.com datadoghq.com nr-data.net newrelic.com
Counts how people use apps and websites: segment.io segment.com mixpanel.com amplitude.com hotjar.com scorecardresearch.com quantserve.com chartbeat.com chartbeat.net
Tells app makers which ads led to installs: appsflyer.com appsflyersdk.com adjust.com branch.io app.link kochava.com
Ads in apps and games: applovin.com applvn.com vungle.com ironsrc.com supersonicads.com inmobi.com chartboost.com
Ads on websites: criteo.com criteo.net taboola.com outbrain.com adnxs.com rubiconproject.com pubmatic.com openx.net casalemedia.com adsrvr.org
Asks about cookies on many websites: cookielaw.org onetrust.com cookiebot.com
Checks that a visitor is a person: hcaptcha.com recaptcha.net
Security certificates for websites: digicert.com sectigo.com globalsign.com lencr.org letsencrypt.org entrust.net usertrust.com
Sets a device's clock: ntp.org nist.gov
FLTR: fltr.us
""".trim().lines().flatMap { line ->
    val (what, names) = line.substringBeforeLast(": ") to line.substringAfterLast(": ")
    names.split(' ').map { it to what }
}.toMap()
