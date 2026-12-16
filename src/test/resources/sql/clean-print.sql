DELETE FROM print_template WHERE code LIKE 'PRNT_TEST%';
DELETE FROM pur_order_item WHERE order_id IN (SELECT id FROM pur_order WHERE doc_no LIKE 'PRNT_TEST%');
DELETE FROM pur_order WHERE doc_no LIKE 'PRNT_TEST%';
DELETE FROM base_material WHERE code LIKE 'PRNT_TEST%';
