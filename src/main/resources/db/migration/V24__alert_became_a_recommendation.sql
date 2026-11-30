-- The Recommendations alert follows the new lists from Finviz (RECOMMENDATIONS_FINVIZ_TODO.md, session 3ב, the user's
-- choices of 29.11.2026): BECAME_A_RECOMMENDATION — a stock among one of the lists' recommendations of the latest
-- download — replaces ENTERED_SHORT_LIST, the old page's alert for a stock of the scan's short list.
--
-- The old kind's alerts are deleted: the rule that made them no longer exists, and the code can't read a kind it no longer
-- has. So is its line of the settings drawer: the new kind has no line, and starts on, as every new kind does.
DELETE FROM alert WHERE alert_type = 'ENTERED_SHORT_LIST';
DELETE FROM alert_setting WHERE alert_type = 'ENTERED_SHORT_LIST';
