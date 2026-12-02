package portfolioboss.ai;

/**
 * How the month's news reads for someone holding the stock, the newest weighing most (a week's until 2.12.2026).
 * {@code NEGATIVE} is one of the dot's three warning signs (AI_ANALYSIS_TODO.md, decision 6). The names are JSON values.
 */
public enum Sentiment {
    POSITIVE,
    NEUTRAL,
    NEGATIVE
}
