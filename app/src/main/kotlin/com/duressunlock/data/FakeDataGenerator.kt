package com.duressunlock.data

import java.util.Calendar
import kotlin.random.Random

/** Builds a plausible, boring, entirely fictional phone's worth of data. */
object FakeDataGenerator {
    private const val MIN = 60_000L
    private const val HOUR = 60 * MIN
    private const val DAY = 24 * HOUR

    private val firstNames = listOf(
        "Emma", "Liam", "Olivia", "Noah", "Ava", "Ethan", "Sophia", "Mason", "Mia", "Lucas",
        "Isabella", "James", "Charlotte", "Benjamin", "Amelia", "Henry", "Harper", "Daniel",
        "Evelyn", "Jack", "Abigail", "Owen", "Emily", "Sam", "Grace", "Leo", "Chloe", "Ryan",
        "Zoe", "Nathan", "Lily", "Aaron", "Hannah", "Kevin", "Nora", "Marcus", "Priya", "Arjun",
        "Mei", "Kenji", "Sofia", "Diego", "Fatima", "Omar", "Aisha", "Tom", "Rachel", "Chris",
        "Megan", "Tyler", "Jasmine", "Brandon", "Natalie", "Jordan", "Alex", "Taylor",
    )
    private val lastNames = listOf(
        "Smith", "Johnson", "Williams", "Brown", "Jones", "Garcia", "Miller", "Davis", "Martinez",
        "Lopez", "Wilson", "Anderson", "Thomas", "Taylor", "Moore", "Jackson", "Martin", "Lee",
        "Thompson", "White", "Harris", "Clark", "Lewis", "Walker", "Hall", "Young", "King",
        "Wright", "Scott", "Green", "Baker", "Adams", "Nelson", "Carter", "Mitchell", "Patel",
        "Nguyen", "Kim", "Chen", "Singh", "Rivera", "Cooper", "Reed", "Bailey", "Murphy",
    )
    private val companies = listOf(
        "", "", "", "", "Northwind", "Bluepeak Dental", "City Library", "Brightside Realty",
        "Summit Auto", "Greenleaf Café", "Harbor Clinic", "Oakridge School", "Metro Plumbing",
    )
    private val areaCodes = listOf("206", "425", "253", "312", "415", "512", "617", "646", "702", "720", "503", "619")
    private val avatarColors = listOf(
        0xFF5C6BC0, 0xFF26A69A, 0xFFEF5350, 0xFFAB47BC, 0xFFFFA726, 0xFF42A5F5,
        0xFF66BB6A, 0xFFEC407A, 0xFF8D6E63, 0xFF78909C, 0xFF7E57C2, 0xFF29B6F6,
    ).map { it.toInt() }

    // Each conversation: true = sent by the phone's owner.
    private val conversations: List<List<Pair<Boolean, String>>> = listOf(
        listOf(false to "Hey {me} are you still coming tonight?", true to "Yeah should be there around 7", false to "Cool, want me to grab anything?", true to "Maybe some chips if you're passing the store", false to "👍"),
        listOf(true to "Running about 10 min late sorry", false to "No worries, I'll grab a table"),
        listOf(false to "Did you see the game last night??", true to "Only the second half. That last play was unreal", false to "I yelled so loud my neighbor knocked lol"),
        listOf(false to "Can you send me that recipe?", true to "Which one, the lemon chicken?", false to "Yes!", true to "I'll text it to you when I get home"),
        listOf(true to "Happy birthday!! 🎉", false to "Thank youuu ❤️", true to "Hope you have a great day"),
        listOf(false to "What time is the appointment tomorrow?", true to "10:30", false to "Ok thanks"),
        listOf(false to "Can you pick up milk on the way home", true to "Sure, anything else?", false to "Eggs too please", true to "Got it"),
        listOf(true to "Are we still on for Saturday?", false to "Yes! Hiking at 9?", true to "Perfect, I'll drive"),
        listOf(false to "lol look at this", false to "I can't stop laughing", true to "😂😂 that's amazing"),
        listOf(false to "Thanks for helping with the move today {me}", true to "Anytime! Your new place looks great", false to "Pizza is on me next time"),
        listOf(true to "Did you finish the report?", false to "Almost, sending it by end of day", true to "Great, thanks"),
        listOf(false to "Heading to the gym, want to come?", true to "Can't today, maybe tomorrow"),
        listOf(false to "Movie starts at 8:15", true to "I'll meet you out front", false to "Got the tickets already"),
        listOf(true to "Left my charger at your place I think", false to "Yep it's here, I'll bring it Monday"),
        listOf(false to "Do you know a good mechanic?", true to "The place on 5th is decent", false to "Thanks I'll call them"),
        listOf(true to "Dinner was so good, thanks again", false to "Glad you came! Let's do it again soon"),
        listOf(false to "Is the wifi password still the same?", true to "Yeah it's on the fridge"),
        listOf(false to "Call me when you get a chance", true to "Will do after work"),
        listOf(true to "On my way", false to "Ok see you soon"),
        listOf(false to "How was the trip?", true to "Really nice, weather was perfect", false to "Send pics!", true to "Will do"),
        listOf(false to "Don't forget we have the meeting at 2", true to "Thanks for the reminder"),
        listOf(true to "Want to grab lunch?", false to "Sure, the usual place?", true to "Yep 12:30"),
        listOf(false to "Happy birthday {me}!! 🎉🎂", true to "Aww thank you!!", false to "Drinks this weekend to celebrate?"),
        listOf(false to "{me}! Long time, how have you been?", true to "Good! Busy with work, you?", false to "Same lol. We should catch up soon"),
        listOf(false to "Is this still {me}'s number?", true to "Yep, who's this?", false to "It's me, got a new phone haha"),
        listOf(false to "Plants need watering while I'm away, can you check on them?", true to "No problem, Tuesday and Friday?", false to "You're the best"),
    )
    private val momTexts = listOf(
        listOf(false to "Hi {me}, did you eat today?", true to "Yes mom 😅", false to "Ok good. Call me this weekend", true to "Will do, love you"),
        listOf(false to "Grandma says hi", true to "Tell her hi back!"),
        listOf(false to "{me} can you call your aunt this week? She misses you", true to "Yes I will, promise"),
    )
    private val shortCodes = listOf(
        "32665" to listOf("Your verification code is %06d. Do not share this code with anyone."),
        "72166" to listOf("Your package has been delivered. Reply STOP to opt out."),
        "45678" to listOf("Reminder: your appointment is tomorrow at 9:00 AM. Reply C to confirm."),
        "86753" to listOf("Your pharmacy order is ready for pickup."),
    )

    private val emailTemplates = listOf(
        Triple("Order Updates", "orders@shopnorthwind.com", "Your order has shipped" to "Good news! Your order #%d is on its way and should arrive in 2-3 business days.\n\nTrack your package from your account page.\n\nThanks for shopping with us."),
        Triple("Parcelly", "noreply@parcelly.com", "Delivery scheduled for tomorrow" to "Your parcel is scheduled for delivery tomorrow between 9am and 1pm. No signature required."),
        Triple("City Library", "notices@citylibrary.org", "Items due soon" to "This is a courtesy reminder that 2 items on your account are due in 3 days. You can renew online."),
        Triple("Weekly Digest", "digest@morningbrief.news", "Your weekly roundup" to "Here are this week's most read stories, a few recipes to try and the weekend weather outlook."),
        Triple("Brightside Bank", "alerts@brightside-bank.com", "Your statement is ready" to "Your monthly statement is now available. Sign in to view it."),
        Triple("Fitness Club", "hello@peakfitclub.com", "New classes this month" to "We've added early morning spin and weekend yoga sessions. Book in the app."),
        Triple("Cloud Photos", "no-reply@cloudphotos.app", "Your memories from this week" to "We put together a few highlights from your photos. Take a look!"),
        Triple("Streamly", "info@streamly.tv", "New this week" to "Three new seasons just landed, plus our picks for movie night."),
        Triple("Utility Services", "billing@metroutility.com", "Your bill is available" to "Your latest bill is available. Autopay is enabled, no action needed."),
        Triple("Travel Deals", "deals@skyhopfares.com", "Weekend getaways from \$89" to "Escape for the weekend with our lowest fares of the season."),
    )
    private val personalSubjects = listOf(
        "Photos from Saturday" to "Here are the pictures from the weekend! Some great ones of everyone at the lake.",
        "Re: plans for next month" to "That works for me. Let's figure out the details closer to the date.",
        "Quick question" to "Hey, do you still have the contact for the electrician you used? Thanks!",
        "Notes from today" to "Attached are the notes from today's meeting. Let me know if I missed anything.",
        "Re: schedule" to "Thursday afternoon is best for me. Does 3pm work?",
    )

    private val eventTitles = listOf(
        "Dentist", "Team meeting", "Lunch with %s", "Gym", "Haircut", "Dinner at %s's",
        "Car service", "Book club", "Soccer practice", "Call with %s", "Groceries", "Yoga",
        "Coffee with %s", "Parent-teacher meeting", "Movie night",
    )
    private val eventColors = listOf(0xFF4285F4, 0xFF0B8043, 0xFFD50000, 0xFFF4511E, 0xFF8E24AA, 0xFF039BE5).map { it.toInt() }

    private val history = listOf(
        "10-day weather forecast" to "weather.example.com/forecast",
        "Easy weeknight pasta recipes" to "www.allrecipes.com/pasta",
        "How long to boil an egg" to "www.google.com/search?q=how+long+to+boil+an+egg",
        "Local news - Traffic update" to "news.example.com/local",
        "Movie showtimes near me" to "www.google.com/search?q=movie+showtimes",
        "Best hiking trails nearby" to "www.alltrails.com",
        "Wikipedia - Golden retriever" to "en.wikipedia.org/wiki/Golden_Retriever",
        "Pharmacy hours" to "www.google.com/search?q=pharmacy+hours",
        "Fix a leaky faucet" to "www.youtube.com/results?search_query=fix+leaky+faucet",
        "Wikipedia - Pacific Ocean" to "en.wikipedia.org/wiki/Pacific_Ocean",
        "Sports scores" to "www.espn.com",
        "Banana bread recipe" to "www.allrecipes.com/banana-bread",
    )

    private val notes = listOf(
        "Groceries" to "Milk\nEggs\nBread\nApples\nChicken\nRice\nCoffee",
        "Gift ideas" to "Mom - scarf or book\nDad - grill tools\nSam - board game",
        "Movies to watch" to "The one with the time loop\nThat documentary about octopuses\nThe new animated one",
        "Packing list" to "Charger\nSunscreen\nHiking shoes\nRain jacket\nSnacks",
        "To do" to "Call dentist\nRenew library books\nReturn package\nOil change",
        "Workout" to "Mon - run 3k\nWed - legs\nFri - swim\nSun - long walk",
        "Wifi" to "Guest network: HomeGuest\nRouter in the hallway closet",
    )

    fun randomOwnerName(rnd: Random = Random): String = "${firstNames.random(rnd)} ${lastNames.random(rnd)}"

    fun firstNameOf(owner: String) = owner.trim().substringBefore(' ')

    /** [ownerName]: the user's own name from settings, blank for a random one. */
    fun generate(seed: Long = System.nanoTime(), ownerName: String = ""): FakeData {
        val rnd = Random(seed)
        val now = System.currentTimeMillis()
        val owner = ownerName.trim().ifEmpty { randomOwnerName(rnd) }
        val me = firstNameOf(owner)
        fun personal(s: String) = s.replace("{me}", me)

        fun phone(): String = areaCodes.random(rnd) + (200 + rnd.nextInt(800)).toString() + rnd.nextInt(10000).toString().padStart(4, '0')

        // --- contacts
        val usedNames = HashSet<String>()
        val contacts = ArrayList<Contact>()
        if (rnd.nextFloat() < 0.8f) contacts += Contact(Ids.next(), "Mom", phone(), color = avatarColors.random(rnd), favorite = true)
        if (rnd.nextFloat() < 0.6f) contacts += Contact(Ids.next(), "Dad", phone(), color = avatarColors.random(rnd), favorite = rnd.nextBoolean())
        val contactCount = 28 + rnd.nextInt(20)
        while (contacts.size < contactCount) {
            val first = firstNames.random(rnd)
            if (first.equals(me, ignoreCase = true)) continue   // keep the owner's name unique
            val last = lastNames.random(rnd)
            val name = if (rnd.nextFloat() < 0.15f) first else "$first $last"
            if (!usedNames.add(name)) continue
            val email = if (rnd.nextFloat() < 0.4f) "${first.lowercase()}.${last.lowercase()}@${listOf("gmail.com", "outlook.com", "yahoo.com", "icloud.com").random(rnd)}" else ""
            contacts += Contact(
                id = Ids.next(),
                name = name,
                phone = phone(),
                email = email,
                company = companies.random(rnd),
                favorite = rnd.nextFloat() < 0.1f,
                color = avatarColors.random(rnd),
            )
        }
        val people = contacts.filter { it.name != "Mom" && it.name != "Dad" }

        // --- message threads
        val threads = ArrayList<MsgThread>()
        val threadPeople = people.shuffled(rnd).take(9 + rnd.nextInt(6))
        val mom = contacts.firstOrNull { it.name == "Mom" }
        val threadTargets = (listOfNotNull(mom) + threadPeople)
        threadTargets.forEachIndexed { index, c ->
            val convo = if (c == mom) momTexts.random(rnd) else conversations.random(rnd)
            // Most recent threads first: spread over ~3 weeks, recent ones within hours.
            var t = now - (index * index * 3 * HOUR) - rnd.nextLong(20 * MIN, 5 * HOUR)
            val msgs = convo.map { (out, body) ->
                t += rnd.nextLong(MIN, 25 * MIN)
                Msg(Ids.next(), personal(body), t, out, read = true)
            }.toMutableList()
            // A couple of recent unread incoming messages.
            if (index < 3 && !msgs.last().outgoing && rnd.nextBoolean()) {
                msgs[msgs.lastIndex] = msgs.last().copy(read = false)
            }
            threads += MsgThread(Ids.next(), c.phone, msgs)
        }
        shortCodes.shuffled(rnd).take(2 + rnd.nextInt(2)).forEach { (code, bodies) ->
            val t = now - rnd.nextLong(HOUR, 9 * DAY)
            val body = bodies.random(rnd).let { if (it.contains("%06d")) it.format(rnd.nextInt(1_000_000)) else it }
            threads += MsgThread(Ids.next(), code, listOf(Msg(Ids.next(), body, t, outgoing = false, read = true)))
        }

        // --- call log
        val callPeople = (listOfNotNull(mom) + people.shuffled(rnd).take(10))
        val calls = (0 until 18 + rnd.nextInt(18)).map {
            val unknown = rnd.nextFloat() < 0.12f
            val number = if (unknown) phone() else callPeople.random(rnd).phone
            val type = when (rnd.nextInt(10)) {
                in 0..3 -> CallEntry.CALL_OUT
                in 4..7 -> CallEntry.CALL_IN
                else -> CallEntry.CALL_MISSED
            }
            CallEntry(
                id = Ids.next(),
                number = number,
                time = now - rnd.nextLong(30 * MIN, 21 * DAY),
                type = type,
                durationSec = if (type == CallEntry.CALL_MISSED) 0 else rnd.nextInt(15, 1500),
            )
        }.sortedByDescending { it.time }

        // --- email
        val emails = ArrayList<Email>()
        emailTemplates.shuffled(rnd).take(8).forEachIndexed { i, (from, addr, content) ->
            emails += Email(
                Ids.next(), from, addr, content.first,
                "Hi $me,\n\n" + content.second.let { if (it.contains("%d")) it.format(100000 + rnd.nextInt(900000)) else it },
                now - (i * 9 * HOUR) - rnd.nextLong(MIN * 10, HOUR * 6), read = i > 2,
            )
        }
        personalSubjects.shuffled(rnd).take(3).forEach { (subj, body) ->
            val c = people.filter { it.email.isNotEmpty() }.randomOrNull(rnd) ?: people.random(rnd)
            val addr = c.email.ifEmpty { "${c.name.substringBefore(' ').lowercase()}@gmail.com" }
            val signed = "Hi $me,\n\n$body\n\n${c.name.substringBefore(' ')}"
            emails += Email(Ids.next(), c.name, addr, subj, signed, now - rnd.nextLong(HOUR, 6 * DAY), read = rnd.nextFloat() < 0.7f, starred = rnd.nextFloat() < 0.3f)
        }
        emails.sortByDescending { it.time }

        // --- calendar
        val cal = Calendar.getInstance()
        val events = (0 until 14 + rnd.nextInt(8)).map {
            cal.timeInMillis = now
            cal.add(Calendar.DAY_OF_YEAR, rnd.nextInt(-12, 30))
            cal.set(Calendar.HOUR_OF_DAY, rnd.nextInt(8, 20))
            cal.set(Calendar.MINUTE, listOf(0, 15, 30, 45).random(rnd))
            cal.set(Calendar.SECOND, 0)
            val start = cal.timeInMillis
            val title = eventTitles.random(rnd).let { if (it.contains("%s")) it.format(people.random(rnd).name.substringBefore(' ')) else it }
            CalEvent(Ids.next(), title, start, start + listOf(30, 45, 60, 90).random(rnd) * MIN, "", eventColors.random(rnd))
        }.sortedBy { it.start }

        // --- photos: none generated (procedural pictures look fake). The gallery shows only
        // decoy-camera shots and real photos chosen in settings.
        val photos = emptyList<Photo>()

        val hist = history.shuffled(rnd).take(7 + rnd.nextInt(5)).mapIndexed { i, (title, url) ->
            HistoryEntry(Ids.next(), title, "https://$url", now - i * rnd.nextLong(2 * HOUR, 20 * HOUR))
        }

        val noteList = notes.shuffled(rnd).take(3 + rnd.nextInt(3)).mapIndexed { i, (title, body) ->
            Note(Ids.next(), title, body, now - i * rnd.nextLong(DAY, 9 * DAY))
        }

        val alarms = listOf(
            Alarm(Ids.next(), 6 + rnd.nextInt(2), listOf(0, 15, 30, 45).random(rnd), "Work", true, 0b0111110),
            Alarm(Ids.next(), 8 + rnd.nextInt(2), listOf(0, 30).random(rnd), "Weekend", rnd.nextBoolean(), 0b1000001),
            Alarm(Ids.next(), 17, 30, "Gym", false, 0b0010100),
        )

        return FakeData(
            ownerName = owner,
            ownerPhone = phone(),
            contacts = contacts.sortedBy { it.name.lowercase() },
            threads = threads,
            calls = calls,
            emails = emails,
            events = events,
            photos = photos,
            history = hist,
            notes = noteList,
            alarms = alarms,
        )
    }
}
