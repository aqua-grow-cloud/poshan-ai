-- Starter classification for meals, from notes on how a nutrition clinic groups them (docs/research). Three attribute
-- classes, all attached to a root category "All meals", so a recipe put in it (or anywhere below it) can be described.
-- Reference data the operator can rename, extend or delete in the UI afterwards. Safe to run once: a class whose name
-- already exists is left alone, and an existing root category called "All meals" is reused. The labels say what a meal
-- is, never what it treats.
DO $$
DECLARE
    root_id  UUID;
    spec     RECORD;
    class_id UUID;
    attr_id  UUID;
    label    TEXT;
    place    INTEGER;
BEGIN
    SELECT id INTO root_id FROM catalogue.category WHERE parent_id IS NULL AND lower(name) = 'all meals';
    IF root_id IS NULL THEN
        root_id := gen_random_uuid();
        INSERT INTO catalogue.category (id, name, parent_id, created_at, updated_at)
        VALUES (root_id, 'All meals', NULL, now(), now());
    END IF;

    FOR spec IN
        SELECT * FROM (VALUES
            ('Suited for', 'MULTI', ARRAY['Weight management', 'Gut-friendly', 'Anti-inflammatory', 'Heart-friendly',
                'Blood-sugar friendly', 'Bone and joint support', 'Recovery', 'Pre-workout', 'Post-workout']),
            ('Season', 'SINGLE', ARRAY['Summer', 'Monsoon', 'Winter', 'All year']),
            ('Rich in', 'MULTI', ARRAY['Protein', 'Fibre', 'Healthy fats', 'Complex carbohydrates', 'Iron', 'Calcium'])
        ) AS starter (name, kind, labels)
    LOOP
        CONTINUE WHEN EXISTS (SELECT 1 FROM catalogue.attribute_class WHERE lower(name) = lower(spec.name));

        class_id := gen_random_uuid();
        INSERT INTO catalogue.attribute_class (id, name, created_at, updated_at)
        VALUES (class_id, spec.name, now(), now());
        INSERT INTO catalogue.attribute_class_category (class_id, category_id) VALUES (class_id, root_id);

        -- Each class holds one attribute of the same name.
        attr_id := gen_random_uuid();
        INSERT INTO catalogue.attribute (id, class_id, name, kind, position, created_at, updated_at)
        VALUES (attr_id, class_id, spec.name, spec.kind, 0, now(), now());

        place := 0;
        FOREACH label IN ARRAY spec.labels LOOP
            INSERT INTO catalogue.attribute_option (id, attribute_id, label, position)
            VALUES (gen_random_uuid(), attr_id, label, place);
            place := place + 1;
        END LOOP;
    END LOOP;
END
$$;
