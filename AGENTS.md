
## 1.11.0 (vc 13) — دیدن در آینده
- `core/WatchLater.kt`: فهرست مستقل (`pmb_watch_later`) روی همان `Favorite` + `FavoritesCodec`.
- `core/SavedFilter.kt`: `days()`/`hours()`/`apply()` خالص و تست‌شده (`SavedFilterTest`).
- `Jalali.timeLabel`/`hourOf` برای ساعت محلی با ارقام فارسی.
- `ui/SavedButtons.kt`: `WatchLaterButton` (Bookmark/BookmarkBorder) در کارت‌ها، pager، player و دیالوگ.
- `FavoritesScreen`: دو بخش + چیپ فیلتر روز/ساعت؛ `Tab.Favorites` حالا «ذخیره‌ها» با آیکون Bookmark.
- `BackupCodec.SCHEMA = 3` با `watchLater` (سازگار با 1 و 2).
- کلیدهای فیلتر: انتخاب روز، فیلتر ساعت را صفر می‌کند؛ فیلتر منقضی خودکار پاک می‌شود.
