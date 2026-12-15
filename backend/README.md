# Leaderboard backend (Supabase)

The secret friends leaderboard needs somewhere to share totals between phones.
It uses one table on [Supabase](https://supabase.com) (free tier).
Everything else in Unlit stays on the phone.

## Set it up (about 5 minutes)

1. Make a free account at supabase.com and create a new project (pick a region in Europe).
2. Open **SQL Editor**, paste [`schema.sql`](schema.sql) and press **Run**.
3. Open **Project Settings > API**. Copy the **Project URL** and the **anon public** key.
4. On your computer, add them to `local.properties` in the project folder (this file is never uploaded to GitHub):

   ```
   SUPABASE_URL=https://xxxxxxxx.supabase.co
   SUPABASE_ANON_KEY=eyJhbGciOi...
   ```

5. For builds on GitHub, add the same two values as repository secrets:
   **Settings > Secrets and variables > Actions > New repository secret**.
6. Rebuild the app. In Unlit: Settings, tap **Version** 7 times, opt in.

## What is shared

Only when you opt in: a random device id, your nickname, your group code,
and for each day your total phone minutes and most used app.
**Leave leaderboard** deletes all of it from the server.

The anon key is public by design. Anyone who has the app (and so the key)
could read the table, so never put anything private in a nickname.
