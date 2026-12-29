-- Kalp Ritmi: hızlı yapılacaklar (kutular + görevler) ve plan etkinlikleri
create table if not exists KrTodoCategories (
    id integer primary key autoincrement,
    name text not null unique,
    position integer not null default 0
);
create table if not exists KrTodos (
    id integer primary key autoincrement,
    category text not null default 'Genel',
    text text not null,
    done integer not null default 0,
    position integer not null default 0,
    created_at integer not null default 0
);
create table if not exists KrPlanEvents (
    id integer primary key autoincrement,
    title text not null,
    date text not null,
    recurring integer not null default 0
);
insert or ignore into KrTodoCategories(name, position) values ('Genel', 0);
