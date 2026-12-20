PRAGMA foreign_keys=OFF;
BEGIN TRANSACTION;
CREATE TABLE banks(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            code TEXT NOT NULL UNIQUE,
            name TEXT NOT NULL,
            builtin INTEGER NOT NULL DEFAULT 0,
            version INTEGER NOT NULL DEFAULT 1,
            created_at INTEGER NOT NULL
        );
INSERT INTO banks VALUES(1,'qa_v14','QA 夹具词库',0,1,1797459362514);
CREATE TABLE lexicon(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            headword TEXT NOT NULL COLLATE NOCASE,
            phonetic TEXT NOT NULL DEFAULT '',
            pos TEXT NOT NULL DEFAULT '',
            meaning TEXT NOT NULL DEFAULT '',
            example TEXT NOT NULL DEFAULT '',
            example_zh TEXT NOT NULL DEFAULT '',
            mnemonic TEXT NOT NULL DEFAULT '',
            tier INTEGER NOT NULL DEFAULT 1
        );
INSERT INTO lexicon VALUES(1,'apple','/ˈæpl/','n.','苹果','An apple a day keeps the doctor away.','一天一苹果，医生远离我。','',1);
INSERT INTO lexicon VALUES(2,'banana','/bəˈnɑːnə/','n.','香蕉','She peeled a banana.','她剥了一根香蕉。','',1);
INSERT INTO lexicon VALUES(3,'cherry','/ˈtʃeri/','n.','樱桃','A bowl of cherries.','一碗樱桃。','',2);
INSERT INTO lexicon VALUES(4,'delta','/ˈdeltə/','n.','三角洲；希腊字母 Δ','The river delta is fertile.','河流三角洲很肥沃。','',2);
INSERT INTO lexicon VALUES(5,'echo','/ˈekoʊ/','n.','回声','He heard an echo in the cave.','他在山洞里听到回声。','',2);
INSERT INTO lexicon VALUES(6,'forest','/ˈfɔːrɪst/','n.','森林','They walked through the forest.','他们穿过森林。','',1);
CREATE TABLE bank_words(
            bank_id INTEGER NOT NULL,
            lexicon_id INTEGER NOT NULL,
            ord INTEGER NOT NULL,
            PRIMARY KEY(bank_id, lexicon_id)
        );
INSERT INTO bank_words VALUES(1,1,1);
INSERT INTO bank_words VALUES(1,2,2);
INSERT INTO bank_words VALUES(1,3,3);
INSERT INTO bank_words VALUES(1,4,4);
INSERT INTO bank_words VALUES(1,5,5);
INSERT INTO bank_words VALUES(1,6,6);
CREATE TABLE progress(
            lexicon_id INTEGER PRIMARY KEY,
            state INTEGER NOT NULL DEFAULT 0,
            ease REAL NOT NULL DEFAULT 2.5,
            interval_days INTEGER NOT NULL DEFAULT 0,
            reps INTEGER NOT NULL DEFAULT 0,
            lapses INTEGER NOT NULL DEFAULT 0,
            due_at INTEGER NOT NULL DEFAULT 0,
            last_review_at INTEGER NOT NULL DEFAULT 0,
            last_grade INTEGER NOT NULL DEFAULT -1
        , fsrs_state INTEGER NOT NULL DEFAULT 0, fsrs_stability REAL NOT NULL DEFAULT 0, fsrs_difficulty REAL NOT NULL DEFAULT 0, fsrs_interval_days INTEGER NOT NULL DEFAULT 0, fsrs_last_review_at INTEGER NOT NULL DEFAULT 0, sm2_state INTEGER NOT NULL DEFAULT 0, sm2_interval_days INTEGER NOT NULL DEFAULT 0);
INSERT INTO progress VALUES(1,2,2.5,3,2,0,1797714962514,1797545762514,5,0,0.0,0.0,0,0,2,3);
INSERT INTO progress VALUES(2,3,2.60000000000000008,10,4,1,1797804962514,1797632162514,5,0,0.0,0.0,0,0,3,10);
CREATE TABLE review_log(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            lexicon_id INTEGER NOT NULL,
            bank_id INTEGER NOT NULL,
            grade INTEGER NOT NULL,
            prev_state INTEGER NOT NULL DEFAULT 0,
            prev_interval INTEGER NOT NULL DEFAULT 0,
            new_interval INTEGER NOT NULL DEFAULT 0,
            ease REAL NOT NULL DEFAULT 2.5,
            at INTEGER NOT NULL
        );
CREATE TABLE bookmarks(
            lexicon_id INTEGER PRIMARY KEY,
            created_at INTEGER NOT NULL
        );
CREATE TABLE card_folders(
             id INTEGER PRIMARY KEY AUTOINCREMENT,
             name TEXT NOT NULL,
             is_default INTEGER NOT NULL DEFAULT 0,
             created_at INTEGER NOT NULL,
             sort INTEGER NOT NULL DEFAULT 0
           );
INSERT INTO card_folders VALUES(1,'卡片夹',1,1797718562000,0);
INSERT INTO card_folders VALUES(2,'QA空夹',0,1797718562514,1);
CREATE TABLE folder_items(
             folder_id INTEGER NOT NULL,
             lexicon_id INTEGER NOT NULL,
             created_at INTEGER NOT NULL,
             PRIMARY KEY(folder_id, lexicon_id)
           );
CREATE TABLE learning_events(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            event_key TEXT NOT NULL UNIQUE,
            lexicon_id INTEGER NOT NULL,
            bank_id INTEGER NOT NULL,
            kind TEXT NOT NULL,
            grade INTEGER NOT NULL,
            at INTEGER NOT NULL,
            use_fsrs INTEGER NOT NULL,
            log_id INTEGER,
            before_json TEXT NOT NULL,
            after_json TEXT NOT NULL,
            audit TEXT NOT NULL DEFAULT '[]',
            revoked INTEGER NOT NULL DEFAULT 0
        , duration_ms INTEGER);
INSERT INTO learning_events VALUES(1,'qa-v14-baseline-1',1,1,'BASELINE',-1,1797545762514,0,NULL,'null','[2,2.5,3,2,0,1797714962514,1797545762514,5,0,0,0,0,0,2,3]','[]',0,NULL);
INSERT INTO learning_events VALUES(2,'qa-v14-baseline-2',2,1,'BASELINE',-1,1797632162514,0,NULL,'null','[3,2.6,10,4,1,1797804962514,1797632162514,5,0,0,0,0,0,3,10]','[]',0,NULL);
CREATE TABLE learning_meta(key TEXT PRIMARY KEY,value TEXT NOT NULL);
INSERT INTO learning_meta VALUES('algorithm','SM2');
CREATE TABLE spell_log(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            attempt_key TEXT NOT NULL UNIQUE,
            lexicon_id INTEGER NOT NULL,
            bank_id INTEGER NOT NULL,
            correct INTEGER NOT NULL CHECK(correct IN (0,1)),
            revealed INTEGER NOT NULL CHECK(revealed IN (0,1)),
            elapsed_ms INTEGER NOT NULL CHECK(elapsed_ms>=0),
            at INTEGER NOT NULL
        );
CREATE TABLE study_resume(
            scope TEXT PRIMARY KEY,
            state TEXT NOT NULL
        );
CREATE TABLE undo_stack(
            seq INTEGER PRIMARY KEY AUTOINCREMENT,
            lexicon_id INTEGER NOT NULL,
            bank_id INTEGER NOT NULL,
            log_id INTEGER NOT NULL,
            at INTEGER NOT NULL,
            headword TEXT NOT NULL,
            event_key TEXT,
            before_json TEXT NOT NULL
        );
CREATE TABLE streak_makeups(
            day INTEGER PRIMARY KEY,
            created_at INTEGER NOT NULL
        );
CREATE TABLE personal_word_content(
            lexicon_id INTEGER PRIMARY KEY REFERENCES lexicon(id) ON DELETE CASCADE,
            meaning TEXT,
            example TEXT,
            example_zh TEXT,
            mnemonic TEXT,
            note TEXT NOT NULL DEFAULT '',
            updated_at INTEGER NOT NULL
        );
CREATE TABLE achievement_unlocks(
            badge_id TEXT PRIMARY KEY NOT NULL CHECK(length(trim(badge_id))>0),
            unlocked_at INTEGER NOT NULL CHECK(unlocked_at>=0),
            source TEXT NOT NULL CHECK(source IN ('LEARNING_HISTORY','PERSONAL_CHALLENGE'))
        );
CREATE TABLE word_senses(
            id TEXT PRIMARY KEY NOT NULL CHECK(length(id)=36),
            lexicon_id INTEGER NOT NULL,
            position INTEGER NOT NULL DEFAULT 0 CHECK(position>=0),
            pos TEXT NOT NULL DEFAULT '',
            definition TEXT NOT NULL DEFAULT '',
            source TEXT NOT NULL DEFAULT '',
            created_at INTEGER NOT NULL DEFAULT 0,
            UNIQUE(lexicon_id, position)
        );
CREATE TABLE sense_examples(
            id TEXT PRIMARY KEY NOT NULL CHECK(length(id)=36),
            sense_id TEXT NOT NULL,
            position INTEGER NOT NULL DEFAULT 0 CHECK(position>=0),
            text TEXT NOT NULL DEFAULT '',
            translation TEXT NOT NULL DEFAULT '',
            source TEXT NOT NULL DEFAULT '',
            UNIQUE(sense_id, position)
        );
CREATE TABLE sense_tags(
            sense_id TEXT NOT NULL,
            tag TEXT NOT NULL CHECK(length(trim(tag))>0),
            PRIMARY KEY(sense_id, tag)
        );
CREATE TABLE sense_recall_events(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            event_key TEXT NOT NULL UNIQUE,
            sense_id TEXT NOT NULL,
            lexicon_id INTEGER NOT NULL,
            grade INTEGER NOT NULL,
            at INTEGER NOT NULL,
            duration_ms INTEGER NOT NULL DEFAULT 0 CHECK(duration_ms>=0),
            revoked INTEGER NOT NULL DEFAULT 0 CHECK(revoked IN (0,1))
        , source TEXT NOT NULL DEFAULT 'AUTO');
DELETE FROM sqlite_sequence;
INSERT INTO sqlite_sequence VALUES('card_folders',2);
INSERT INTO sqlite_sequence VALUES('banks',1);
INSERT INTO sqlite_sequence VALUES('lexicon',6);
INSERT INTO sqlite_sequence VALUES('learning_events',2);
CREATE UNIQUE INDEX idx_lexicon_head ON lexicon(headword COLLATE NOCASE);
CREATE INDEX idx_bank_words_bank_ord ON bank_words(bank_id, ord);
CREATE INDEX idx_progress_due ON progress(due_at);
CREATE INDEX idx_log_ts ON review_log(at);
CREATE INDEX idx_log_lex ON review_log(lexicon_id);
CREATE INDEX idx_log_bank_at_v2 ON review_log(bank_id, at);
CREATE INDEX idx_bookmarks_created ON bookmarks(created_at);
CREATE INDEX idx_folder_items_lex ON folder_items(lexicon_id);
CREATE INDEX idx_learning_word ON learning_events(lexicon_id,id);
CREATE UNIQUE INDEX idx_learning_log ON learning_events(log_id);
CREATE INDEX idx_spell_word ON spell_log(lexicon_id,at);
CREATE INDEX idx_undo_event ON undo_stack(event_key);
CREATE INDEX idx_senses_lexicon ON word_senses(lexicon_id);
CREATE INDEX idx_examples_sense ON sense_examples(sense_id);
CREATE INDEX idx_sense_recall_sense ON sense_recall_events(sense_id,at);
CREATE INDEX idx_sense_recall_word ON sense_recall_events(lexicon_id,at);
COMMIT;
