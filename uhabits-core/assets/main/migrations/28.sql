-- Kalp Ritmi: alışkanlığa özel hızlı notlar
create table if not exists KrNotes (
    id integer primary key autoincrement,
    habit_id integer not null,
    text text not null,
    created_at integer not null,
    updated_at integer not null
);
