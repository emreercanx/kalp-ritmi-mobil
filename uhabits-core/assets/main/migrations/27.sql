-- Kalp Ritmi: alışkanlık türü, hedef yardımcıları, mola, günün bölümü, zincir ve gün seçimi
alter table Habits add column emoji text not null default '';
alter table Habits add column kr_kind text not null default '';
alter table Habits add column minimum real not null default 0;
alter table Habits add column quick_value real not null default 0;
alter table Habits add column weekly_goal real not null default 0;
alter table Habits add column paused_from text not null default '';
alter table Habits add column paused_until text not null default '';
alter table Habits add column day_part text not null default '';
alter table Habits add column stack_after text not null default '';
alter table Habits add column schedule_days integer not null default 0;
