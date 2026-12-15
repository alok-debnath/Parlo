@file:Suppress("ktlint:standard:max-line-length")

package io.github.alokdebnath.parlo.core.messaging.insight

/** Why a message looks like spam or a scam. [TrustedBusinessSender] counts in its favour. */
enum class SpamReason {
    KycOrAccountThreat,
    UtilityDisconnection,
    PrizeOrLottery,
    LoanOffer,
    JobOrEasyMoney,
    InvestmentScam,
    ParcelFee,
    UnpaidToll,
    TaxRefund,
    WrongNumberOpener,
    SuspiciousActivityAlert,
    InheritanceOrTransferScam,
    UrlShortener,
    WhatsAppMoneyLink,
    SuspiciousDomain,
    ApkLink,
    ClickPrompt,
    LinkInText,
    Urgency,
    AsksForSecret,
    TrustedBusinessSender,
}

/** The result of [spamVerdict]. [score] runs from 0 to 100; [likelySpam] is true from [SPAM_THRESHOLD] up. */
data class SpamVerdict(val score: Int, val reasons: List<SpamReason>) {
    val likelySpam: Boolean get() = score >= SPAM_THRESHOLD
}

/** The score at which a message counts as likely spam. */
const val SPAM_THRESHOLD = 50

/**
 * One spam rule. [weight] is added when it matches; a message from a plain phone number adds
 * [phoneWeight] instead, because scammers mostly text from ordinary numbers.
 */
private class Rule(
    val reason: SpamReason,
    val weight: Int,
    val phoneWeight: Int = weight,
    val matches: (body: String, sender: Sender) -> Boolean,
)

private fun pattern(reason: SpamReason, weight: Int, phoneWeight: Int = weight, regex: String): Rule {
    val compiled = Regex(regex, RegexOption.IGNORE_CASE)
    return Rule(reason, weight, phoneWeight) { body, _ -> compiled.containsMatchIn(body) }
}

private const val SHORTENERS =
    """bit\.ly|tinyurl\.com|cutt\.ly|is\.gd|t\.ly|rb\.gy|shorturl\.\w+|tiny\.cc|s\.id|v\.gd|ow\.ly|goo\.gl|rebrand\.ly"""

/** Add a line to extend. The weights are tuned so one weak hint never flags a message alone. */
private val RULES: List<Rule> = listOf(
    pattern(
        SpamReason.KycOrAccountThreat,
        30,
        50,
        """\b(?:kyc|pan|aadhaar|aadhar)\b[^\n]{0,60}\b(?:update|expire[sd]?|expiring|suspend\w*|block\w*|""" +
            """verify|verification|pending|invalid)\b""" +
            """|\b(?:account|apple ?id|icloud|card|wallet|sim|upi)\b[^.\n]{0,40}\b(?:blocked|suspended|locked|deactivated|frozen|restricted|disabled|closed|compromised|on hold)\b""",
    ),
    pattern(
        SpamReason.UtilityDisconnection,
        30,
        50,
        """\b(?:electricity|power|bijli|gas|water)\b[^.\n]{0,60}\b(?:disconnect\w*|cut off|tonight|bill (?:is )?(?:unpaid|pending))\b""",
    ),
    pattern(
        SpamReason.PrizeOrLottery,
        35,
        55,
        """\b(?:lottery|prize|lucky draw|jackpot|winner|you (?:have )?won|congratulations[^\n]{0,40}\bwon)\b""",
    ),
    pattern(
        SpamReason.LoanOffer,
        25,
        50,
        """\bloan\b[^\n]{0,40}\b(?:approved|sanctioned|instant|disburse\w*)\b|\binstant loan\b|\bpre-?approved loan\b""",
    ),
    pattern(
        SpamReason.JobOrEasyMoney,
        40,
        60,
        """work from home|part[- ]time (?:job|work)|\bearn\b[^\n]{0,20}\b(?:per|a) (?:day|hour|week)\b|(?:daily|per day) income|""" +
            """\bjob offer\b|\bwe(?:'re| are) hiring\b|""" +
            """\b(?:like|rate|review) (?:videos|products)\b|[$€£₹]\s?\d[\d,]*\s*(?:/|per|a)\s*(?:day|hour)""",
    ),
    pattern(
        SpamReason.InvestmentScam,
        30,
        50,
        """double your (?:money|investment)|guaranteed returns?|\b(?:crypto\w*|bitcoin|usdt|forex)\b|""" +
            """\binvest\b[^\n]{0,30}\b(?:double|daily returns|profit)\b|trading (?:tips|signals)|100% profit""",
    ),
    pattern(
        SpamReason.ParcelFee,
        30,
        50,
        """\b(?:parcel|package|shipment|delivery)\b[^\n]{0,80}\b(?:on hold|held|unable to (?:be )?deliver\w*|undeliverable|incomplete address|""" +
            """address (?:is )?incomplete|redeliver\w*|customs|re-?schedule|pay\w*\s+(?:a\s+)?(?:small\s+)?(?:fee|charge))""",
    ),
    pattern(
        SpamReason.UnpaidToll,
        35,
        50,
        """\b(?:unpaid|outstanding|overdue)\s+toll|toll\s+(?:balance|fee|violation)|e-?z-?pass""",
    ),
    pattern(
        SpamReason.TaxRefund,
        30,
        50,
        """\b(?:irs|hmrc|tax (?:refund|rebate)|income tax)\b[^\n]{0,60}\b(?:refund|rebate|owed|eligible|claim)\b""",
    ),
    pattern(
        SpamReason.WrongNumberOpener,
        15,
        40,
        """wrong number|\b(?:hi|hello|hey)\b[^\n]{0,20}\b(?:is this|are you)\b[^\n]{0,40}\?|did you get my (?:message|text)|""" +
            """(?:friend|someone) (?:gave|shared) (?:me )?your (?:number|contact)""",
    ),
    pattern(
        SpamReason.SuspiciousActivityAlert,
        30,
        45,
        """(?:suspicious|unusual) (?:activity|transaction|login|sign-?in)|unauthori[sz]ed (?:transaction|access|login)""" +
            """[^\n]{0,80}\b(?:call|visit|contact|reply|click|tap|verify|log ?in)\b""",
    ),
    pattern(
        SpamReason.InheritanceOrTransferScam,
        40,
        60,
        """\binheritance\b|\bnext of kin\b|\bwestern union\b|\bbeneficiary\b[^\n]{0,40}\bfunds?\b|\b\d[\d,.]*\s*million\s*(?:usd|dollars|pounds)\b""",
    ),
    pattern(SpamReason.UrlShortener, 30, 40, regex = """\b(?:$SHORTENERS)/"""),
    pattern(
        SpamReason.WhatsAppMoneyLink,
        35,
        regex = """wa\.me/[^\n]*\b(?:earn|income|profit|loan|invest|job|salary)\b|\b(?:earn|income|profit|loan|invest|job|salary)\b[^\n]*wa\.me/""",
    ),
    pattern(
        SpamReason.SuspiciousDomain,
        30,
        40,
        regex = """\b[a-z0-9-]{2,}\.(?:xyz|top|click|live|shop|buzz|icu|cyou|cfd|sbs|vip|rest)\b""",
    ),
    pattern(SpamReason.ApkLink, 50, regex = """\.apk\b"""),
    pattern(SpamReason.ClickPrompt, 10, 15, """\b(?:click|tap)\s+(?:here|on|the link|below|link|:)|click:?\s*https?"""),
    pattern(SpamReason.LinkInText, 5, 10, """https?://|\bwww\."""),
    pattern(
        SpamReason.Urgency,
        10,
        15,
        """\b(?:immediately|within \d+ hours|today only|last warning|final notice|urgent(?:ly)?|act now|expires? today|last chance)\b""",
    ),
    pattern(
        SpamReason.AsksForSecret,
        40,
        50,
        """(?<!not )(?<!never )(?<!dont )(?<!don't )(?<!don’t )(?<!n't )(?<!not to )\b(?:share|send|tell|give|provide|disclose|reveal|forward|reply with)\b""" +
            """[^.\n]{0,30}\b(?:otp|pin|cvv|password|card number)\b""",
    ),
    Rule(SpamReason.TrustedBusinessSender, -40) { _, sender ->
        sender is Sender.Business &&
            sender.kind in setOf(SenderKind.Transactional, SenderKind.Service, SenderKind.Government)
    },
)

/**
 * Scores a message for spam with fixed offline rules (the table [RULES] in this file).
 *
 * Contacts are never spam. Scam wording (KYC or account threats, prizes, easy-money jobs, parcel
 * fees, shortened links, odd domains, requests for an OTP or PIN, and more) adds points, more so
 * from a plain phone number. Indian DLT ids ending in `-T`, `-S` or `-G` subtract points.
 * The score is capped to 0..100.
 */
fun spamVerdict(address: String, body: String, fromContact: Boolean): SpamVerdict {
    if (fromContact) return SpamVerdict(0, emptyList())
    val sender = parseSender(address)
    val phone = sender is Sender.Phone
    val hits = RULES.filter { it.matches(body, sender) }
    val score = hits.sumOf { if (phone) it.phoneWeight else it.weight }.coerceIn(0, 100)
    return SpamVerdict(score, hits.map { it.reason })
}
