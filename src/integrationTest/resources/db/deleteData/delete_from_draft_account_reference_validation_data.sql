DELETE FROM prosecutors_legacy
WHERE prosecutor_id IN (32010);
DELETE FROM prosecutors
WHERE prosecutor_code IN ('9210', '9212');
DELETE FROM prosecutors_legacy
WHERE prosecutor_id IN (9210, 9211);

DELETE FROM local_justice_areas_legacy
WHERE local_justice_area_id IN (32001, 32002, 32003);
DELETE FROM local_justice_areas
WHERE local_justice_area_id IN (32001, 32002, 32003);
