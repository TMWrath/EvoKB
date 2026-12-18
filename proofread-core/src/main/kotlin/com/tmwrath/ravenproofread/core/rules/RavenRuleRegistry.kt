package com.tmwrath.ravenproofread.core.rules

import com.tmwrath.ravenproofread.core.GrammarRule

/** Single source of truth for the rules shipped by the Raven Proofread app. */
object RavenRuleRegistry {
    fun create(includeFallbackSpelling: Boolean = true): List<GrammarRule> = listOfNotNull(
        AdverbOveruseRule(), ApostrophePossessiveVsPluralRule(), ArticleAAnRule(),
        CapitalizationProperNounRule(), CapitalizationSentenceStartRule(), CommaSpliceRule(),
        CommonGrammarErrorsRule(), RepeatedAgainRedundancyRule(), DoubleSpaceRule(), DoubleWordRule(),
        EllipsisSpacingRule(), HomophoneAffectEffectRule(), HomophoneItsItsRule(),
        HomophoneLooseLoseRule(), HomophoneTheirThereTheyreRule(), HomophoneThenThanRule(),
        HomophoneToTooTwoRule(), HomophoneWereWhereRule(), HomophoneYourYoureRule(), MissingCommaIntroRule(),
        MissingTerminalPunctuationRule(), PrepositionStrandingRule(), PronounCaseRule(), PunctuationSpacingRule(),
        SeededPunctuationRule(),
        QuotationMarkConsistencyRule(), RepeatedWordNearRule(), SentenceLengthRule(),
        SubjectVerbAgreementRule(), if (includeFallbackSpelling) SystemSpellCheckRule() else null,
        TrailingWhitespaceRule(), WeakVerbRule()
    )
}
