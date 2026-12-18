-- appointments table
CREATE TABLE appointment (
    id INTEGER PRIMARY KEY,
    patient TEXT NOT NULL
);
SELECT id, patient FROM appointment WHERE id = 1;
