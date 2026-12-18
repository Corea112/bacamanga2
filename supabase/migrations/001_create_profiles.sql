-- ============================================================================
-- BacaManga - Supabase Profiles Migration, Trigger, Index, & RLS
-- Jalankan seluruh script ini di Supabase Dashboard -> SQL Editor
-- ============================================================================

-- 1. Tabel profiles (tanpa kolom password / password_hash; password dikelola Supabase Auth)
CREATE TABLE IF NOT EXISTS public.profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    username TEXT NOT NULL,
    email TEXT NOT NULL,
    phone TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

-- 2. Unique index case-insensitive untuk mencegah duplikasi username
CREATE UNIQUE INDEX IF NOT EXISTS profiles_username_unique_idx
    ON public.profiles (LOWER(username));

-- 3. Aktifkan Row Level Security (RLS)
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;

-- Hapus policy lama jika re-run migration
DROP POLICY IF EXISTS "Users can view own profile" ON public.profiles;
DROP POLICY IF EXISTS "Users can update own profile" ON public.profiles;

-- Pengguna hanya dapat membaca profil miliknya sendiri
CREATE POLICY "Users can view own profile"
    ON public.profiles
    FOR SELECT
    TO authenticated
    USING (auth.uid() = id);

-- Pengguna hanya dapat memperbarui profil miliknya sendiri
CREATE POLICY "Users can update own profile"
    ON public.profiles
    FOR UPDATE
    TO authenticated
    USING (auth.uid() = id)
    WITH CHECK (auth.uid() = id);

-- 4. Trigger otomatis untuk membuat baris profil saat user mendaftar di auth.users
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    meta_username TEXT;
    meta_phone TEXT;
BEGIN
    meta_username := NULLIF(TRIM(COALESCE(NEW.raw_user_meta_data ->> 'username', '')), '');
    IF meta_username IS NULL THEN
        meta_username := SPLIT_PART(COALESCE(NEW.email, 'user'), '@', 1) || '_' || SUBSTRING(NEW.id::TEXT, 1, 6);
    END IF;

    meta_phone := TRIM(COALESCE(NEW.raw_user_meta_data ->> 'phone', ''));

    INSERT INTO public.profiles (id, username, email, phone)
    VALUES (NEW.id, meta_username, COALESCE(NEW.email, ''), meta_phone);

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;

CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_new_user();

-- 5. RPC aman untuk mengecek ketersediaan username saat registrasi tanpa membuka tabel profiles ke publik
CREATE OR REPLACE FUNCTION public.is_username_available(target_username TEXT)
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
SET search_path = public
AS $$
    SELECT NOT EXISTS (
        SELECT 1
        FROM public.profiles
        WHERE LOWER(username) = LOWER(TRIM(target_username))
    );
$$;

REVOKE ALL ON FUNCTION public.is_username_available(TEXT) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.is_username_available(TEXT) TO anon, authenticated;
