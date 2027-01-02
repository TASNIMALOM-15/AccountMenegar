package com.acm.app

/** Curated platforms with categories and websites. Thousands more come from the bundled logo set. */
object Catalog {
    class Platform(val name: String, val category: String, val domain: String)

    private val RAW = listOf(
        "Email" to "Gmail=gmail.com,Outlook=outlook.com,Hotmail=outlook.com,Yahoo Mail=mail.yahoo.com,Proton Mail=proton.me,Tuta=tuta.com,Zoho Mail=zoho.com,iCloud Mail=icloud.com,AOL Mail=aol.com,GMX=gmx.com,Yandex Mail=mail.yandex.com,Mail.com,Mail.ru,Fastmail=fastmail.com,Hey=hey.com,Mailfence,Posteo=posteo.de,Runbox,StartMail,Temp Mail=temp-mail.org,Guerrilla Mail,SimpleLogin=simplelogin.io,addy.io=addy.io,DuckDuckGo Email=duckduckgo.com,Rediffmail,Naver=naver.com,QQ Mail=mail.qq.com,163 Mail=163.com,Seznam=seznam.cz,Web.de=web.de",
        "Cloud" to "Google Drive=drive.google.com,Google Photos=photos.google.com,OneDrive=onedrive.live.com,Dropbox=dropbox.com,MEGA=mega.io,TeraBox=terabox.com,iCloud=icloud.com,pCloud=pcloud.com,MediaFire=mediafire.com,Box=box.com,Proton Drive=proton.me,Degoo=degoo.com,Yandex Disk=disk.yandex.com,Icedrive=icedrive.net,Internxt=internxt.com,Koofr=koofr.eu,Sync.com=sync.com,Filen=filen.io,Blomp=blomp.com,4shared=4shared.com,Jottacloud,Amazon Drive,Nextcloud,ownCloud,IDrive=idrive.com,Backblaze=backblaze.com,Wasabi,Tresorit=tresorit.com,NordLocker,Hubic,Put.io,Gofile=gofile.io,Pixeldrain,KrakenFiles,1fichier=1fichier.com,Uptobox,Rapidgator,Nitroflare,WeTransfer=wetransfer.com,SwissTransfer,Amazon Photos,Flickr=flickr.com,ImgBB,Imgur=imgur.com",
        "Social" to "Facebook=facebook.com,Instagram=instagram.com,X=x.com,TikTok=tiktok.com,Snapchat=snapchat.com,LinkedIn=linkedin.com,Reddit=reddit.com,Pinterest=pinterest.com,Threads=threads.net,Tumblr=tumblr.com,Quora=quora.com,Bluesky=bsky.app,Mastodon=mastodon.social,VK=vk.com,OK.ru=ok.ru,Likee=likee.video,Kwai,ShareChat,Moj,BeReal,Clubhouse,Truth Social,Gab,MeWe,Minds,Weibo=weibo.com,Douyin,Xiaohongshu,Lemon8,Tinder=tinder.com,Bumble=bumble.com,Badoo,Tagged,Meetup=meetup.com,Nextdoor,Goodreads,Letterboxd,Last.fm=last.fm,Behance=behance.net,Dribbble=dribbble.com,DeviantArt,ArtStation,500px=500px.com,Medium=medium.com,Substack=substack.com,Patreon=patreon.com,Ko-fi=ko-fi.com,Buy Me a Coffee=buymeacoffee.com,YouTube Studio=studio.youtube.com,Meta Business Suite=business.facebook.com",
        "Chat" to "Telegram=telegram.org,WhatsApp=whatsapp.com,WhatsApp Business,Messenger=messenger.com,Signal=signal.org,Discord=discord.com,imo=imo.im,Viber=viber.com,WeChat,LINE,Skype=skype.com,Slack=slack.com,Zoom=zoom.us,Microsoft Teams=teams.microsoft.com,Google Chat,Google Meet,KakaoTalk,Zalo,Kik,Threema,Wire,Element,Matrix,Session,SimpleX,ICQ,Botim,Webex,Jitsi,Guilded,Mattermost,Rocket.Chat",
        "AI" to "ChatGPT=chatgpt.com,OpenAI=platform.openai.com,Claude=claude.ai,Anthropic=console.anthropic.com,Gemini=gemini.google.com,Google AI Studio=aistudio.google.com,NotebookLM,Copilot=copilot.microsoft.com,GitHub Copilot=github.com,Perplexity=perplexity.ai,DeepSeek=chat.deepseek.com,Grok=grok.com,Meta AI,Mistral AI=mistral.ai,Qwen=chat.qwen.ai,Kimi,Midjourney=midjourney.com,Poe=poe.com,Hugging Face=huggingface.co,ElevenLabs=elevenlabs.io,Suno=suno.com,Udio,Leonardo AI=leonardo.ai,Runway=runwayml.com,Pika,Kling,Luma,HeyGen,Synthesia,Ideogram,Playground AI,SeaArt,Civitai,Stability AI,Replicate,Groq,OpenRouter=openrouter.ai,Together AI,Cohere,Cursor=cursor.com,Windsurf,Lovable,Bolt.new=bolt.new,v0=v0.dev,Manus,Genspark,Character.AI,Gamma=gamma.app,Napkin,QuillBot=quillbot.com,Grammarly=grammarly.com,Jasper,Copy.ai,Writesonic,Tome,Remove.bg=remove.bg,Otter.ai",
        "Developer" to "GitHub=github.com,GitLab=gitlab.com,Bitbucket=bitbucket.org,Stack Overflow=stackoverflow.com,Vercel=vercel.com,Netlify=netlify.com,Cloudflare=cloudflare.com,Firebase=firebase.google.com,AWS=aws.amazon.com,Azure=portal.azure.com,Google Cloud=console.cloud.google.com,Oracle Cloud,DigitalOcean=digitalocean.com,Linode,Vultr,Hetzner,OVHcloud,Heroku=heroku.com,Render=render.com,Railway=railway.app,Fly.io=fly.io,Koyeb,Supabase=supabase.com,Appwrite,PocketBase,Neon,PlanetScale,MongoDB Atlas,Redis,Upstash,Replit=replit.com,CodeSandbox,CodePen,StackBlitz,Glitch,Docker Hub=hub.docker.com,npm=npmjs.com,PyPI=pypi.org,Maven Central,Google Play Console=play.google.com/console,App Store Connect,Apple Developer,Postman,RapidAPI,Twilio,SendGrid,Mailgun,Mailchimp=mailchimp.com,Brevo,Sentry,Datadog,New Relic,Jira,Confluence,Linear,SourceForge,Kaggle=kaggle.com,LeetCode,HackerRank,Codeforces,Google Colab",
        "Company" to "Google=google.com,Microsoft=microsoft.com,Apple=apple.com,Amazon=amazon.com,Samsung=samsung.com,Xiaomi=account.xiaomi.com,Huawei,Oppo,Vivo,Realme,OnePlus,Honor,Motorola,Nokia,Sony,LG,Lenovo,HP,Dell,Asus,Acer,Adobe=adobe.com,Meta=meta.com,Mozilla=mozilla.org,Opera,Brave",
        "Video & music" to "YouTube=youtube.com,Netflix=netflix.com,Prime Video=primevideo.com,Disney+,Hulu,Max,Apple TV,Paramount+,Peacock,JioHotstar,SonyLIV,ZEE5,Hoichoi=hoichoi.tv,Chorki=chorki.com,Bongo,Toffee,Binge,iScreen,Deepto Play,Spotify=spotify.com,Apple Music,YouTube Music,SoundCloud=soundcloud.com,Deezer,Tidal,JioSaavn,Gaana,Wynk,Anghami,Audiomack,Twitch=twitch.tv,Kick,Vimeo=vimeo.com,Dailymotion,Rumble,Crunchyroll=crunchyroll.com,Viki,iQIYI,WeTV,MX Player,Plex,Audible,Kindle",
        "Finance" to "bKash=bkash.com,Nagad=nagad.com.bd,Rocket=dutchbanglabank.com,Upay,tap,SureCash,CellFin,NexusPay,Dutch-Bangla Bank,BRAC Bank,Islami Bank Bangladesh,City Bank,Eastern Bank,Prime Bank,Sonali Bank,Janata Bank,Agrani Bank,Pubali Bank,UCB,Mutual Trust Bank,Standard Chartered,HSBC,PayPal=paypal.com,Payoneer=payoneer.com,Wise=wise.com,Skrill=skrill.com,Neteller,Stripe=stripe.com,Revolut,Cash App,Venmo,Zelle,Google Pay,Apple Pay,Samsung Wallet,Paytm,PhonePe,Alipay,Perfect Money,AirTM,WebMoney,Binance=binance.com,Bybit=bybit.com,OKX=okx.com,Coinbase=coinbase.com,KuCoin=kucoin.com,Bitget,MEXC,Gate.io,Kraken,HTX,BingX,Trust Wallet,MetaMask=metamask.io,Phantom,Exodus,Ledger,Trezor,TradingView=tradingview.com,Exness,XM,Pocket Option,Quotex,Interactive Brokers,Robinhood,eToro,Visa,Mastercard,American Express",
        "Shopping" to "Daraz=daraz.com.bd,AliExpress=aliexpress.com,Alibaba=alibaba.com,eBay=ebay.com,Temu=temu.com,Shein,Flipkart,Myntra,Meesho,Walmart,Etsy=etsy.com,Shopify=shopify.com,WooCommerce,Rokomari=rokomari.com,Chaldal=chaldal.com,Pickaboo,Ajkerdeal,Othoba,Bikroy=bikroy.com,Star Tech,Ryans,Foodpanda=foodpanda.com.bd,Pathao=pathao.com,Uber=uber.com,Uber Eats,inDrive,Obhai,Shohoz,Sheba.xyz,Grab,Lyft,Bolt,DoorDash,Zomato,Swiggy,Booking.com=booking.com,Airbnb=airbnb.com,Agoda,Expedia,Trip.com,GoZayaan,ShareTrip,Bangladesh Railway=eticket.railway.gov.bd",
        "Telecom" to "Grameenphone=grameenphone.com,MyGP,Robi=robi.com.bd,Banglalink=banglalink.net,Airtel,Teletalk,Ryze,Skitto,Jio,Vodafone,Google Voice,TextNow,Talkatone,2ndLine",
        "Government" to "National ID Portal=services.nidw.gov.bd,Passport Portal=epassport.gov.bd,BRTA=bsp.brta.gov.bd,e-Tax=etaxnbr.gov.bd,Teachers Portal,Surokkha,myGov=mygov.bd,BRIS Birth Registration",
        "Work" to "Upwork=upwork.com,Fiverr=fiverr.com,Freelancer=freelancer.com,PeoplePerHour,Toptal,99designs,Indeed=indeed.com,Glassdoor,Bdjobs=bdjobs.com,Remote.com,Deel,Google Workspace,Microsoft 365,Notion=notion.so,Trello=trello.com,Asana=asana.com,ClickUp,Monday.com=monday.com,Todoist,Evernote,OneNote,Obsidian,Airtable,Canva=canva.com,Figma=figma.com,CapCut=capcut.com,Picsart,Freepik=freepik.com,Envato,Shutterstock,Adobe Stock,Vecteezy,Flaticon,Pexels,Pixabay,Unsplash,Creative Market,Gumroad,Teespring,Redbubble,Printful,DocuSign,Calendly,Loom,Miro,Zapier,Make,n8n,HubSpot,Salesforce,Zendesk",
        "Gaming" to "Steam=store.steampowered.com,Epic Games=epicgames.com,PlayStation=playstation.com,Xbox=xbox.com,Nintendo=accounts.nintendo.com,Google Play Games,Roblox=roblox.com,Garena Free Fire=ff.garena.com,PUBG Mobile,BGMI,Call of Duty Mobile,Mobile Legends,Clash of Clans,Clash Royale,Brawl Stars,Supercell ID,Riot Games,Valorant,League of Legends,EA,Ubisoft,Battle.net,Rockstar Games,GOG,itch.io,Minecraft,Genshin Impact,HoYoverse,eFootball,EA FC,8 Ball Pool,Candy Crush,Ludo King,Chess.com=chess.com,Lichess",
        "Learning" to "Coursera=coursera.org,Udemy=udemy.com,edX,Khan Academy,Duolingo=duolingo.com,10 Minute School=10minuteschool.com,Shikho,Ostad,Bohubrihi,Programming Hero,Phitron,Skillshare,LinkedIn Learning,Pluralsight,Codecademy,freeCodeCamp,DataCamp,Brilliant,Google Classroom,Microsoft Learn,ResearchGate,Academia.edu,Google Scholar,ORCID,Turnitin,Chegg,Quizlet,Kahoot",
        "Hosting & domain" to "Namecheap=namecheap.com,GoDaddy=godaddy.com,Hostinger=hostinger.com,Bluehost,SiteGround,Porkbun,Dynadot,NameSilo,cPanel,WordPress=wordpress.com,Blogger=blogger.com,Wix,Squarespace,Webflow,Freenom,DuckDNS,No-IP,InfinityFree,000webhost",
        "Security & VPN" to "NordVPN=nordvpn.com,ExpressVPN,Surfshark,Proton VPN,CyberGhost,Private Internet Access,Mullvad,Windscribe,TunnelBear,Hotspot Shield,Cloudflare WARP,Psiphon,Turbo VPN,Bitwarden=bitwarden.com,LastPass,1Password,Dashlane,KeePass,NordPass,Proton Pass,Authy,Google Authenticator,Microsoft Authenticator,2FAS,Aegis,Ente Auth,Kaspersky,Bitdefender,Avast,McAfee,Norton,ESET"
    )

    val all: List<Platform> = RAW.flatMap { (cat, list) ->
        list.split(",").map { e -> Platform(e.substringBefore('='), cat, e.substringAfter('=', "")) }
    }

    fun key(s: String): String = s.lowercase().filter { it.isLetterOrDigit() || it == '+' }

    private val byKey = HashMap<String, Platform>().apply { all.forEach { if (key(it.name) !in this) put(key(it.name), it) } }
    private val byDomain = HashMap<String, String>().apply {
        all.forEach { if (it.domain.isNotEmpty() && it.domain !in this) put(it.domain, it.name) }
    }

    fun category(name: String): String? = byKey[key(name)]?.category
    fun exact(name: String): String? = byKey[key(name)]?.name

    fun website(name: String): String {
        val d = byKey[key(name)]?.domain.orEmpty()
        return if (d.isNotEmpty()) "https://$d" else "https://www.google.com/search?q=" + name.trim().replace(" ", "+") + "+login"
    }

    /** "https://accounts.google.com/x" -> "Google", "android://..@com.foo.bar/" -> "Bar". */
    fun fromUrl(url: String): String {
        if (url.startsWith("android://")) {
            val pkg = url.substringAfter('@').trim('/')
            val p = pkg.split('.')
            val guess = if (p.size > 1) p[1] else pkg
            return exact(guess) ?: guess.replaceFirstChar { it.uppercase() }
        }
        var host = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':').lowercase()
        host = host.removePrefix("www.")
        if (host.isEmpty()) return ""
        var h = host
        while (h.contains('.')) {
            byDomain[h]?.let { return it }
            h = h.substringAfter('.')
        }
        val parts = host.split('.')
        val core = if (parts.size >= 3 && parts[parts.size - 2].length <= 3) parts[parts.size - 3]
        else if (parts.size >= 2) parts[parts.size - 2] else host
        return exact(core) ?: core.replaceFirstChar { it.uppercase() }
    }
}
