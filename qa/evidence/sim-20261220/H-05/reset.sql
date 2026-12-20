DELETE FROM spell_log WHERE attempt_key GLOB '0a050000-0000-4000-8000-000000000001/*';
SELECT 'del='||changes();
UPDATE study_resume SET state='{"key":"0a050000-0000-4000-8000-000000000001","words":[[3834,1]],"index":0,"input":"","checked":false,"correct":false,"revealed":false,"attempt":0,"errors":[],"elapsedMs":0,"summary":false}' WHERE scope='spell/1/-1/true/true';
SELECT 'upd='||changes();
