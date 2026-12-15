package io.github.alokdebnath.parlo.core.messaging.insight

/**
 * Friendly name for a business sender header such as `HDFCBK` or `Google`, or null when unknown.
 *
 * Matching ignores case and punctuation. If the whole header is unknown, its first 6 and then
 * first 5 characters are tried, so variants like `HDFCBN` or `ICICIT` still resolve.
 * The tables are best effort and meant to be extended: add a line to the right object.
 */
fun businessName(header: String): String? {
    val key = header.filter { it.isLetterOrDigit() }.uppercase()
    return sequenceOf(key, key.take(6), key.take(5)).firstNotNullOfOrNull {
        IndianBusinessNames.table[it] ?: GlobalBusinessNames.table[it]
    }
}

/** Sender headers used by Indian banks, apps and government bodies. */
internal object IndianBusinessNames {
    val table: Map<String, String> = buildMap {
        fun add(name: String, vararg headers: String) = headers.forEach { put(it, name) }
        // Banks
        add("HDFC Bank", "HDFCBK", "HDFCBN", "HDFCBC", "HDFCB")
        add("ICICI Bank", "ICICIB", "ICICIT", "ICICIN", "ICICI")
        add("SBI", "SBIINB", "SBIUPI", "SBIPSG", "SBICRD", "SBIOTP", "SBIBNK", "SBYONO")
        add("Axis Bank", "AXISBK", "AXISBN", "AXISMB", "AXISB")
        add("Kotak Bank", "KOTAKB", "KOTAKM", "KMBANK", "KOTAK")
        add("Yes Bank", "YESBNK", "YESBK")
        add("IDFC First Bank", "IDFCFB", "IDFCBK", "IDFCFR")
        add("IndusInd Bank", "INDUSB", "INDUSI")
        add("Punjab National Bank", "PNBSMS", "PNBBNK", "PUNBNK")
        add("Bank of Baroda", "BOBSMS", "BOBTXN", "BARODA", "BOBCRD")
        add("Canara Bank", "CANBNK", "CANARA", "CNRBNK")
        add("Union Bank", "UNIONB", "UBINBK", "UBISMS")
        add("AU Small Finance Bank", "AUBANK", "AUSFBL")
        add("Federal Bank", "FEDBNK", "FEDERL")
        add("RBL Bank", "RBLBNK", "RBLCRD")
        add("Bank of India", "BOIIND", "BOISMS")
        add("IDBI Bank", "IDBIBK", "IDBIBN")
        add("Indian Bank", "INDBNK", "INDIAN")
        add("Standard Chartered", "SCBANK", "STDCHT")
        // Payments and wallets
        add("Paytm", "PAYTMB", "PAYTMM", "PAYTM", "PYTM")
        add("PhonePe", "PHONEPE", "PHNEPE", "PHNPE")
        add("Google Pay", "GOOGPAY", "GPAYIN", "GPAY")
        add("Amazon Pay", "AMZPAY", "AMZNPY")
        add("MobiKwik", "MOBIKW", "MBKWIK", "MOBKWK")
        add("CRED", "CREDIN", "CRED")
        add("BHIM / NPCI", "BHIMUP", "NPCIBH", "NPCI")
        add("LazyPay", "LAZYPY")
        // Telecom
        add("Jio", "JIOPAY", "JIOINF", "JIOCNT", "JIONET", "JIOHLP", "JIO")
        add("Airtel", "AIRTEL", "AIRTLP", "AIRMNY", "AIRBNK")
        add("Vi", "VODAFO", "VIINFO", "VIBILL", "VISERV", "VILCRM")
        add("BSNL", "BSNLTN", "BSNLIN", "BSNL")
        // Shopping, food, travel
        add("Flipkart", "FLPKRT", "FLIPKT", "FLPKART")
        add("Myntra", "MYNTRA", "MYNTRN")
        add("Meesho", "MEESHO")
        add("Swiggy", "SWIGGY", "SWIGGI")
        add("Zomato", "ZOMATO")
        add("Blinkit", "BLINKT", "BLNKIT", "GROFRS")
        add("Zepto", "ZEPTON", "ZEPTO")
        add("BigBasket", "BIGBSK", "BBSKET", "BIGBAS")
        add("Ola", "OLACAB", "OLAMNY")
        add("Rapido", "RAPIDO", "RAPIDM")
        add("IRCTC", "IRCTCI", "IRCTC")
        add("MakeMyTrip", "MAKEMT", "MMTRIP", "MKMYTP")
        add("Goibibo", "GOIBIB", "GOIBIO")
        add("IndiGo", "INDIGO")
        add("Air India", "AIRIND", "AINDIA")
        add("Vistara", "VISTAR", "VISTRA")
        add("redBus", "REDBUS", "REDBSE")
        add("BookMyShow", "BMSHOW", "BOOKMY")
        add("Nykaa", "NYKAAA", "NYKAAE")
        add("Lenskart", "LNSKRT")
        add("Urban Company", "URBNCO")
        // Government
        add("UIDAI (Aadhaar)", "UIDAI", "AADHAR")
        add("Income Tax Department", "INCTAX", "ITDEPT")
        add("EPFO", "EPFOHO", "EPFIND", "EPFOIN")
        add("DigiLocker", "DGLOCK", "DIGLKR", "DIGLOC")
        add("CoWIN", "COWIN", "CWINAP")
        add("GST", "GSTNIN", "GSTIND")
        // Insurance, investing, delivery, streaming
        add("LIC", "LICIND", "LICOFI")
        add("HDFC Life", "HDFCLF")
        add("SBI Life", "SBILIF")
        add("Star Health", "STARHL")
        add("Zerodha", "ZERODH")
        add("Groww", "GROWWZ", "GROWW", "GROWWI")
        add("Upstox", "UPSTOX")
        add("Bajaj Finserv", "BAJFIN")
        add("Delhivery", "DELHVY", "DELVRY")
        add("Blue Dart", "BLDART", "BLUDRT")
        add("Ekart", "EKARTL", "EKART")
        add("DTDC", "DTDCIN")
        add("Tata Power", "TATAPW")
        add("Netflix", "NTFLIX", "NETFLX")
        add("Hotstar", "HOTSTR", "HOTSTA")
    }
}

/** Sender ids used outside India: banks, wallets, carriers, tech and delivery brands. */
internal object GlobalBusinessNames {
    val table: Map<String, String> = buildMap {
        fun add(name: String, vararg headers: String) = headers.forEach { put(it, name) }
        add("Google", "GOOGLE", "GOOGL")
        add("Apple", "APPLE", "ICLOUD")
        add("Microsoft", "MICROSOFT", "MSFT")
        add("Amazon", "AMAZON", "AMZNIN", "AMZNSL", "AMAZNS")
        add("Uber", "UBER", "UBERIN", "UBERTX")
        add("Lyft", "LYFT")
        add("PayPal", "PAYPAL")
        add("Venmo", "VENMO")
        add("Cash App", "CASHAPP")
        add("Zelle", "ZELLE")
        add("WhatsApp", "WHATSAPP")
        add("Meta (Facebook)", "FACEBOOK", "FBOOK", "META")
        add("Instagram", "INSTAGRAM")
        add("Telegram", "TELEGRAM")
        add("X (Twitter)", "TWITTER")
        add("LinkedIn", "LINKEDIN")
        add("Airbnb", "AIRBNB")
        add("DoorDash", "DOORDASH")
        add("Netflix", "NETFLIX")
        add("Spotify", "SPOTIFY")
        add("HSBC", "HSBC", "HSBCIN")
        add("Citi", "CITI", "CITIBANK")
        add("Chase", "CHASE", "JPMCHASE")
        add("Bank of America", "BOFA", "BANKOFAMERICA")
        add("Wells Fargo", "WELLSFARGO", "WFARGO")
        add("Capital One", "CAPITALONE")
        add("American Express", "AMEX", "AMERICANEXPRESS")
        add("Barclays", "BARCLAYS", "BARCLAYCARD")
        add("Lloyds Bank", "LLOYDS")
        add("NatWest", "NATWEST")
        add("Santander", "SANTANDER")
        add("Revolut", "REVOLUT")
        add("Wise", "WISE")
        add("Monzo", "MONZO")
        add("Coinbase", "COINBASE")
        add("Binance", "BINANCE")
        add("M-Pesa", "MPESA")
        add("Safaricom", "SAFARICOM")
        add("Grab", "GRAB")
        add("Shopee", "SHOPEE")
        add("Lazada", "LAZADA")
        add("DHL", "DHL")
        add("FedEx", "FEDEX")
        add("UPS", "UPS")
        add("USPS", "USPS")
        add("Royal Mail", "ROYALMAIL")
        add("Verizon", "VERIZON")
        add("AT&T", "ATT")
        add("T-Mobile", "TMOBILE")
        add("Vodafone", "VODAFONE")
        add("Orange", "ORANGE")
        add("Telstra", "TELSTRA")
    }
}
