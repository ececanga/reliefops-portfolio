-- Fictional scenarios in real Turkish locations, not reports of actual incidents.
-- Run after application startup has applied Flyway.
-- Fixed IDs make re-running safe: existing records and changes made through the UI are preserved.
BEGIN;

INSERT INTO incidents (id, title, location, created_at) VALUES
    ('de000000-0000-4000-8000-000000000001', '[DEMO] Bafra flood response', 'Bafra, Samsun', now() - interval '2 days'),
    ('de000000-0000-4000-8000-000000000002', '[DEMO] Yakutiye winter shelter support', 'Yakutiye, Erzurum', now() - interval '1 day'),
    ('de000000-0000-4000-8000-000000000003', '[DEMO] Antakya temporary housing support', 'Antakya, Hatay', now() - interval '12 hours')
ON CONFLICT (id) DO NOTHING;

INSERT INTO relief_requests
    (id, incident_id, description, location, urgency, status, created_at, updated_at)
VALUES
    ('de100000-0000-4000-8000-000000000001', 'de000000-0000-4000-8000-000000000001',
     '[DEMO] Deliver 120 five-litre bottles of drinking water for 40 households after a water-supply interruption', 'Bafra, Samsun / Temporary accommodation point', 'CRITICAL', 'OPEN', now() - interval '10 hours', now() - interval '10 hours'),
    ('de100000-0000-4000-8000-000000000002', 'de000000-0000-4000-8000-000000000001',
     '[DEMO] Deliver 30 cleaning kits with gloves, detergent and rubbish bags for flood-damaged homes', 'Bafra, Samsun / Neighbourhood distribution point', 'HIGH', 'IN_PROGRESS', now() - interval '9 hours', now() - interval '5 hours'),
    ('de100000-0000-4000-8000-000000000003', 'de000000-0000-4000-8000-000000000001',
     '[DEMO] Distribute 100 portions of hot soup, rice and bread to temporarily displaced residents', 'Bafra, Samsun / Meal distribution point', 'HIGH', 'FULFILLED', now() - interval '8 hours', now() - interval '2 hours'),
    ('de100000-0000-4000-8000-000000000004', 'de000000-0000-4000-8000-000000000002',
     '[DEMO] Supply 40 thick blankets and 20 sleeping mats for people staying overnight during heavy snowfall', 'Yakutiye, Erzurum / Temporary winter shelter', 'HIGH', 'OPEN', now() - interval '7 hours', now() - interval '7 hours'),
    ('de100000-0000-4000-8000-000000000005', 'de000000-0000-4000-8000-000000000002',
     '[DEMO] Deliver 25 winter coats, wool socks and waterproof boots in assorted adult sizes', 'Yakutiye, Erzurum / Clothing collection point', 'MEDIUM', 'IN_PROGRESS', now() - interval '6 hours', now() - interval '3 hours'),
    ('de100000-0000-4000-8000-000000000006', 'de000000-0000-4000-8000-000000000002',
     '[DEMO] Request for 10 electric heaters withdrawn after residents moved to a centrally heated shelter', 'Yakutiye, Erzurum / Temporary winter shelter', 'MEDIUM', 'CANCELLED', now() - interval '5 hours', now() - interval '1 hour'),
    ('de100000-0000-4000-8000-000000000007', 'de000000-0000-4000-8000-000000000003',
     '[DEMO] Supply 30 packs of size 3 and 4 nappies, baby wipes and 40 packs of sanitary pads', 'Antakya, Hatay / Temporary housing distribution point', 'MEDIUM', 'OPEN', now() - interval '4 hours', now() - interval '4 hours'),
    ('de100000-0000-4000-8000-000000000008', 'de000000-0000-4000-8000-000000000003',
     '[DEMO] Deliver 12 drying racks and 24 washing-up basins for shared household use', 'Antakya, Hatay / Temporary housing distribution point', 'LOW', 'FULFILLED', now() - interval '3 hours', now() - interval '30 minutes'),
    ('de100000-0000-4000-8000-000000000009', 'de000000-0000-4000-8000-000000000003',
     '[DEMO] Prepare 30 school stationery sets with notebooks, pencils, erasers and colouring pencils', 'Antakya, Hatay / Community learning space', 'LOW', 'OPEN', now() - interval '2 hours', now() - interval '2 hours')
ON CONFLICT (id) DO NOTHING;

COMMIT;
