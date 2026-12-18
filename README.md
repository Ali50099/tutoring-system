# Репетиторский центр

Центр назначает занятия ученикам и отмечает оплату.

Автор: Абдуллаев Али Муслимович, группа ЗП2.24

## Состав системы
- gateway — nginx, единственный вход :8080
- learners-service — ученики, CRUD
- lessons-service — занятия, CRUD, кэш Redis, вызывает другие сервисы
- notify-service — уведомления в лог
- PostgreSQL 16 (volume db_data), Redis 7

## Запуск
~~~bash
cp .env.example .env   # и заполнить значения
docker compose up -d --build
docker compose ps
~~~

## Проверка
~~~bash
curl http://localhost:8080/api/learners
curl http://localhost:8080/api/lessons
curl http://localhost:8080/api/notifications
./scripts/check.sh
~~~

## Документация
Схемы C4 — docs/architecture.md, картинки — docs/*.png, конфликт — git-conflict.md.
Образы: ali50099/tutoring-learners:1.0, ali50099/tutoring-lessons:1.0, ali50099/tutoring-notify:1.0

## Портфолио
- Паспорт проекта: portfolio/Pasport_proekta_Abdullaev.pdf
- Презентация: portfolio/Prezentatsiya_Abdullaev.pdf
- Отчёт со скриншотами: portfolio/Otchet_Abdullaev.pdf
