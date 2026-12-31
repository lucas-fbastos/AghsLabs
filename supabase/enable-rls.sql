-- Hides the app's tables from Supabase's Data API: row level security without policies denies everyone
-- but the table owner. The backend must connect as that owner (normally "postgres").
-- Run it in the SQL editor after creating the tables, and again whenever a table is added.
DO $$
DECLARE
    app_table text;
BEGIN
    FOREACH app_table IN ARRAY ARRAY[
        'ability', 'hero', 'hero_roles', 'item', 'item_ability', 'item_attribute', 'learning', 'liked_matches',
        'match_request', 'patch', 'player', 'pro_match', 'pro_match_player', 'pro_player', 'role', 'team', 'user', 'user_learning'
    ] LOOP
        EXECUTE format('ALTER TABLE public.%I ENABLE ROW LEVEL SECURITY', app_table);
    END LOOP;
END $$;
