# Raven Proofread — Test Corpus v2 (FROZEN 2026-07-20)

> **Status: LOCKED.** Tyler approved "use what we have" on 2026-07-20.
> The lab app's test runner MUST pass this corpus as written. If a test case
> is later found to be wrong (tag says fire but shouldn't, or vice versa),
> the test must be updated to match v2 behavior, not the corpus re-tweaked.

The lab app loads this file and runs the engine against every line. Each line tagged with the rule(s) it should trigger. A "missed" finding (rule expected but didn't fire) is a bug. An "unexpected" finding (rule fired but not expected) is a false positive.

## Format

```
# comment (line ignored)
# rule:<rule-id>
<text>
```

Multiple rules per line:
```
# rule:double-word # rule:homophone-its-its
the the cat with It's tail
```

Empty lines ignored. Lines may be wrapped in `# no-rule:ok` to assert no finding fires.

Lines starting with `# no-rule` followed by text rules (e.g. `# no-rule (because ...)`) document why no rule fires.

Lines MUST be standalone (one sentence or phrase). Multi-sentence lines should be wrapped in `# rule:` with the rule that fires on the relevant part — multi-sentence test cases belong in the "Multi-Rule Lines" section at the bottom.

---

## Tier 1 — ERROR Rules

### `double-word`

```
# rule:double-word
the the cat sat on the mat
# rule:double-word
I I went to the store yesterday
# rule:double-word
but but no really
# rule:double-word
She said yes, and and then she left
# no-rule:ok (different pronouns, repeated for style)
her her brother is named John
# no-rule:ok
the cat sat on the mat
# no-rule:ok
that was a very good idea
# no-rule:ok
she said she would come
```

### `homophone-its-its`

```
# rule:homophone-its-its (possessive expected, contraction used)
The dog wagged It's tail happily
# rule:homophone-its-its (missing apostrophe)
Its a beautiful day outside today
# rule:homophone-its-its (possessive but typed wrong with apostrophe)
The cat licked It`s paw and purred softly
# no-rule:ok (contraction is correct)
I think it's going to rain later
# no-rule:ok (possessive is correct)
Its tail wagged when she came home
# no-rule:ok
It's been a long week
# no-rule:ok
its tail wagged
# no-rule:ok
it's raining outside
# no-rule:ok
it's a good day
```

### `article-a-an`

```
# rule:article-a-an (vowel sound needs "an")
She ate a apple for lunch today
# rule:article-a-an (consonant sound needs "a")
The cat is an cat sitting on the mat
# rule:article-a-an (silent h needs "an")
a honest man came to the door
# rule:article-a-an (consonant "y" sound needs "a")
She is an unique person
# rule:article-a-an (vowel sound needs "an")
I want a egg for breakfast
# no-rule:ok (an + vowel sound is correct)
an apple
# no-rule:ok
a cat
# no-rule:ok (silent h)
an honest man
# no-rule:ok (consonant y sound)
a university
# no-rule:ok
a unique idea
# no-rule:ok
an umbrella
# no-rule:ok (one starts with w sound)
a one-time offer
# no-rule:ok (hour starts with silent h)
an hour
```

### `missing-comma-intro`

```
# rule:missing-comma-intro (subordinator at start)
Although tired she kept working.
# rule:missing-comma-intro (transition word)
However she disagreed with the plan.
# rule:missing-comma-intro (subordinator + participle)
While walking home I saw a fox.
# rule:missing-comma-intro (participial phrase at start)
Running fast he caught the bus.
# rule:missing-comma-intro (time adverb at start)
Yesterday I went to the store.
# rule:missing-comma-intro (prepositional phrase at start, 4+ words)
In the morning the sun rose slowly.
# no-rule:ok (introductory prepositional phrase, only 3 words — within budget)
At noon they ate lunch.
# no-rule:ok (intro is the subject, not a phrase)
After eating she felt better.
# no-rule:ok (no intro phrase)
I went to the store yesterday.
```

### `system-spell-check`

```
# rule:system-spell-check
I recieve your mesage loud and cleer
# rule:system-spell-check
She definately knows the diference
# rule:system-spell-check
The beutiful flowre was given too her
# no-rule:ok
I receive your message loud and clear
# no-rule:ok
She definitely knows the difference
```

---

## Tier 2 — WARNING Rules

### `repeated-word-near`

```
# rule:repeated-word-near
He said he said yes to the offer
# rule:repeated-word-near
It was very very cold outside today
# rule:repeated-word-near
her her eyes were bright blue
# no-rule:ok
the cat and the dog played together
# no-rule:ok
I went and she came with me
# no-rule:ok
he said yes and she said no
```

### `capitalization-sentence-start`

```
# rule:capitalization-sentence-start
Hello. there. How are you?
# rule:capitalization-sentence-start
Wait! really? I can't believe it.
# rule:capitalization-sentence-start
"hello," he said quietly to me.
# rule:capitalization-sentence-start (document starts with lowercase)
i went to the store yesterday.
# no-rule:ok (Mr. abbreviation)
Mr. Smith arrived late to the meeting.
# no-rule:ok (abbreviation)
U.S.A. is in North America.
# no-rule:ok (continuing after ellipsis, not new sentence)
...and then she left quietly.
```

### `capitalization-proper-noun`

```
# rule:capitalization-proper-noun (uses known name across sentences)
John went to the store. Later, john went home.
# rule:capitalization-proper-noun (multi-word known name)
We visited the Eiffel Tower. The eiffel tower was amazing.
# no-rule:ok
John went to the store. Later, John went home.
# no-rule:ok
The Eiffel Tower was amazing.
```

### `homophone-then-than`

```
# rule:homophone-then-than (comparative + then → should be than)
She is taller then her brother.
# rule:homophone-then-than (comparative implied by context)
We left than we arrived on time.
# rule:homophone-then-than
I did worse then I expected.
# rule:homophone-then-than
Rather then fight, he walked away.
# no-rule:ok
I like pizza more than pasta tonight
# no-rule:ok (then = temporal)
First we ate, then we danced
# no-rule:ok
taller than me
# no-rule:ok
later than I expected
```

### `homophone-affect-effect`

```
# rule:homophone-affect-effect (noun needed: effect)
The weather had a strong affect on me.
# rule:homophone-affect-effect (verb needed: affect)
He wanted to effect change in the world.
# rule:homophone-affect-effect (noun needed)
The affect of the drug was immediate.
# rule:homophone-affect-effect (verb needed)
The rain will effect the crops badly.
# no-rule:ok (verb is correct)
The loud noise affects my concentration.
# no-rule:ok (noun is correct, plural)
The medicine had no side effects on him.
# no-rule:ok
had no effect on him
# no-rule:ok
will affect the outcome
# no-rule:ok (verb meaning "to bring about")
to effect a smooth transition
```

### `homophone-to-too-two`

```
# rule:homophone-to-too-two (too = excessively)
There was to much sugar in the cake.
# rule:homophone-to-too-two (too = also)
I want to go to but I can't come.
# rule:homophone-to-too-two (two = number, before verb "go")
Two go to the store for bread.
# rule:homophone-to-too-two (too = excessively)
It was to bad to be true.
# rule:homophone-to-too-two (too = excessively)
I have to problems with this.
# no-rule:ok
I am going to the store now
# no-rule:ok
She has two cats and one dog
# no-rule:ok
I want to come too
# no-rule:ok
me too, and you too
```

### `homophone-their-there-theyre`

```
# rule:homophone-their-there-theyre (possessive needed)
There house is on fire right now.
# rule:homophone-their-there-theyre (contraction needed)
Their it is, sitting on the table.
# rule:homophone-their-there-theyre (missing apostrophe in contraction)
Theyre going to the movies tonight.
# rule:homophone-their-there-theyre (contraction needed, ends with -ing)
Their going to the movies.
# rule:homophone-their-there-theyre (contraction needed)
There going to be late.
# no-rule:ok
Their house is on fire
# no-rule:ok
They're going to the movies tonight
# no-rule:ok (adverb usage is correct)
There goes my hero, there he is now
# no-rule:ok (expletive there)
There are many stars tonight
# no-rule:ok
their book, their pen, their idea
```

### `homophone-your-youre`

```
# rule:homophone-your-youre (contraction needed)
Your beautiful when you smile at me.
# rule:homophone-your-youre (possessive needed, contraction used)
You're book is on the table over there.
# rule:homophone-your-youre (contraction needed)
Your going to love this present.
# rule:homophone-your-youre (contraction needed)
Your the best friend I have.
# no-rule:ok
you're welcome for the help today
# no-rule:ok
your smile lights up the whole room
# no-rule:ok
You're beautiful when you smile
# no-rule:ok
your book is on the table
# no-rule:ok
You're the best friend I have
```

### `homophone-loose-lose`

```
# rule:homophone-loose-lose (lose = misplace)
Don't loose your keys at school.
# rule:homophone-loose-lose (lose = shed weight)
I want to loose weight this year.
# rule:homophone-loose-lose (lose = not win)
We will loose the game if we play badly.
# rule:homophone-loose-lose (lose = misplace)
I always loose my keys.
# no-rule:ok (loose = not tight)
She wore loose clothing to the party.
# no-rule:ok
The dog has a loose tooth
# no-rule:ok
I don't want to lose this game
# no-rule:ok
I always lose my keys
```

### `apostrophe-possessive-vs-plural`

```
# rule:apostrophe-possessive-vs-plural (decade as plural, no apostrophe)
The 1990's were a great decade.
# rule:apostrophe-possessive-vs-plural
The 1980's had great music.
# rule:apostrophe-possessive-vs-plural (plural noun, no apostrophe)
The apple's on the table are red.
# rule:apostrophe-possessive-vs-plural (plural noun, no apostrophe)
The car's in the parking lot are blue.
# no-rule:ok (possessive singular)
John's book is on the shelf.
# no-rule:ok (possessive singular)
The dog's bone was hidden under the bed.
# no-rule:ok (decade plural, no apostrophe)
The 1990s were a great decade.
# no-rule:ok (plural noun, no apostrophe)
The apples on the table are red.
# no-rule:ok (p and q are idiomatic, ignored)
mind your p's and q's
```

### `subject-verb-agreement`

```
# rule:subject-verb-agreement (3rd person needs doesn't)
He don't know the answer to the question.
# rule:subject-verb-agreement
She don't care about the outcome.
# rule:subject-verb-agreement (plural needs were)
They was here just yesterday.
# rule:subject-verb-agreement
We was late to the meeting again.
# rule:subject-verb-agreement (plural noun was)
The cats was sleeping on the bed.
# rule:subject-verb-agreement (3rd person singular noun don't)
The dog don't know any tricks.
# no-rule:ok
I don't know what you mean
# no-rule:ok
He doesn't know what you mean
# no-rule:ok
They were here yesterday
# no-rule:ok
The cat is sleeping
# no-rule:ok
The dogs are barking
```

### `pronoun-case`

```
# rule:pronoun-case (objective needed)
Me and him went to the movies.
# rule:pronoun-case (objective needed)
Between you and I, this is a secret.
# rule:pronoun-case (objective needed for compound subject)
Her and I are best friends forever.
# rule:pronoun-case (objective needed)
Give it to John and I please.
# rule:pronoun-case (objective needed)
Me and her went to the store.
# no-rule:ok
He and I went to the store
# no-rule:ok
This is between you and me only
# no-rule:ok
Give it to John and me
# no-rule:ok
She and I are best friends
```

---

## Tier 3 — HINT Rules

### `comma-splice`

```
# rule:comma-splice
I went home, I was tired and hungry.
# rule:comma-splice
She left, he stayed behind.
# rule:comma-splice
The cat purred, the dog barked.
# no-rule:ok (conjunction after comma)
I went home, and I was tired.
# no-rule:ok (no comma splice, single clause with conjunction)
I went home tired and hungry.
# no-rule:ok (semicolon is correct)
She left; he stayed behind.
```

### `weak-verb`

```
# rule:weak-verb (passive voice: was + past participle + by)
The book was written by a famous author.
# rule:weak-verb (progressive passive: is being + past participle)
The cake is being eaten by the children.
# rule:weak-verb (progressive passive)
She is being helped by her friends.
# no-rule:ok (was + -ing verb is past continuous, not passive)
He was walking down the street slowly.
# no-rule:ok (active, descriptive "is")
She is tall and beautiful today.
# no-rule:ok (linking verb, normal)
There are many stars tonight.
# no-rule:ok (linking verb, normal)
He seems tired.
```

### `adverb-overuse`

```
# rule:adverb-overuse (3 adverbs in row — over the limit)
She very really wanted the chocolate cake.
# rule:adverb-overuse (2 adverbs in row)
He spoke quietly and softly to the child.
# rule:adverb-overuse (3 adverbs)
She very quietly quickly left the room.
# rule:adverb-overuse (3 adverbs)
He really truly deeply wanted to go.
# no-rule:ok (1 adverb)
He spoke quietly to the child.
# no-rule:ok (2 adverbs is OK per default budget of 3)
She very quickly left the room.
# no-rule:ok
He ran fast
```

### `sentence-length`

```
# rule:sentence-length (over 40 words)
The quick brown fox jumps over the lazy dog and then runs through the forest and across the meadow and into the barn where it collapses on the hay and falls asleep immediately because the day was long and the journey was hard and the fox was very tired and needed rest badly right now.
# no-rule:ok
The cat sat on the mat.
# no-rule:ok
I went to the store, bought some bread, and came home.
```

### `double-space`

```
# rule:double-space
hello  world how are you
# rule:double-space
hello   world   how are you
# rule:double-space
the  cat  sat  on  the  mat
# no-rule:ok (tabs, not double spaces)
hello	world with a tab here
# no-rule:ok
hello world how are you
```

### `trailing-whitespace`

```
# rule:trailing-whitespace
hello world   
# rule:trailing-whitespace
another line   
# no-rule:ok
hello world
# no-rule:ok
this is fine
```

### `ellipsis-spacing`

```
# rule:ellipsis-spacing (space-dot-dot-dot-space)
Wait ... what did you say?
# rule:ellipsis-spacing (space-dot-dot-dot)
Then ... silence.
# rule:ellipsis-spacing (two dots)
She waited .. patiently.
# rule:ellipsis-spacing (four dots, ambiguous)
He wrote.... and then stopped.
# no-rule:ok (proper unicode ellipsis)
Wait… what did you say?
# no-rule:ok
Then… silence.
# no-rule:ok (no spaces)
Wait...what?
# no-rule:ok (one space, acceptable per spec)
Wait... what?
```

### `quotation-mark-consistency`

These tests need the lab app to provide document-level context (mode: straight or smart quotes).

```
# rule:quotation-mark-consistency (mixed: straight opening, smart closing)
# doc-mode: straight
"hello,” she said, "how are you?”
# rule:quotation-mark-consistency (smart quote in straight-mode document)
# doc-mode: straight
“hello,” she said.
# no-rule:ok (consistent straight quotes)
# doc-mode: straight
"Hello," she said, "how are you?"
# no-rule:ok (consistent smart quotes)
# doc-mode: smart
“Hello,” she said.
# no-rule:ok (consistent single quotes)
# doc-mode: single
'hello,' she said.
```

### `preposition-stranding`

```
# rule:preposition-stranding
Who are you talking to?
# rule:preposition-stranding
What did you put it in?
# rule:preposition-stranding
Where are you going to?
# no-rule:ok (formal: preposition fronted)
To whom did you give it?
# no-rule:ok (no preposition at end)
The book I read was great.
```

---

## Multi-Rule Lines

For stress testing the engine when multiple rules fire on the same sentence.

```
# rule:double-word # rule:homophone-its-its
The the cat with It's tail wagged.
# rule:subject-verb-agreement # rule:homophone-to-too-two
He don't have to much to say.
# rule:homophone-your-youre # rule:capitalization-sentence-start
i think your going too love this present.
# rule:homophone-their-there-theyre # rule:article-a-an
There going to a apple orchard.
# rule:missing-comma-intro # rule:repeated-word-near
Running quickly she ate ate an apple.
# rule:ellipsis-spacing # rule:double-space
Wait ...  what she said hello.
```

---

## Expected-Not-Fired Sanity Checks

These should produce ZERO findings — they exist to make sure rules don't false-positive on clean text.

```
# no-rule:ok
The quick brown fox jumps over the lazy dog.
# no-rule:ok
She went to the store and bought some bread.
# no-rule:ok
I think it's going to be a great day.
# no-rule:ok
Their house is on the corner of Main Street.
# no-rule:ok
You're going to love this book, I promise.
# no-rule:ok
He is taller than his brother by two inches.
# no-rule:ok
The effects of the medicine were noticeable.
# no-rule:ok
We don't want to lose this game tonight.
# no-rule:ok
There are two birds in the tree outside.
# no-rule:ok
The dog's bone was buried in the backyard.
# no-rule:ok
An apple a day keeps the doctor away.
# no-rule:ok
After dinner, we watched a movie.
# no-rule:ok
She gave it to John and me.
# no-rule:ok
After the meeting, we all went home.
# no-rule:ok
"Well," she said, "that's interesting."
# no-rule:ok
Wait… what did you say?
```

---

## Personal Dictionary Tests

These verify the personal dictionary integration. The dictionary contains: `wrath`, `Raven`, `Iphone` (user's preference for their phone brand capitalization).

```
# no-rule:ok (wrath is in personal dictionary)
wrath is the name of our project
# no-rule:ok (Iphone in dict, so lowercase is accepted; Raven always capitalized)
Iphone is a good phone. Raven is also good.
# no-rule:ok
Raven is a good project. Raven writers love it.
# rule:capitalization-proper-noun (not in dictionary — should fire)
Schrodinger walked into the bar.
```

---

## Stress: High False-Positive Risk Lines

These are sentences where naive rules would false-positive but the rules must stay silent.

```
# no-rule:ok (possessive after apostrophe-s is intentional)
It's John's book.
# no-rule:ok (linking verb is correct usage)
She is a doctor.
# no-rule:ok (linking verb is correct usage)
The book was on the table.
# no-rule:ok (dialog tag repeated word with different role)
"The cat," she said, "the cat is gone."
# no-rule:ok (intentional repetition for emphasis)
It is what it is.
# no-rule:ok (proper noun style: lowercase design brand)
iPhone is a phone brand.
# no-rule:ok (sentence fragment with no internal capitalization issue)
"Stop!"
```

---

## Reader-Provided Difficult Cases

Cases that catch corner cases in rule logic.

```
# rule:double-word (after punctuation, dialog)
"No, no," she said, shaking her head.
# rule:double-word (intentional repetition allowed, dialog)
"That's that," he announced.
# rule:capitalization-sentence-start (mid-sentence quote)
She whispered, "hello," and walked away.
# no-rule:ok (deictic adverb usage is correct)
There goes my hero.
# rule:pronoun-case (formal usage, rare exception)
Between you and I, this is awkward but correct in formal English.
# rule:adverb-overuse (within budget of 3)
He spoke softly, gently, quietly.
```
