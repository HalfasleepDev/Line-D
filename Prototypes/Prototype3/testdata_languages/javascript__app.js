const express = require('express');
const app = express();

function greet(name) {
    return `Hello ${name}`;
}

app.get('/', (req, res) => res.send(greet('world')));
console.log('listening');
