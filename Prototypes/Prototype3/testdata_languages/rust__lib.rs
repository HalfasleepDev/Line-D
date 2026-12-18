use std::collections::HashMap;

pub fn count(words: &[&str]) -> HashMap<String, usize> {
    let mut map = HashMap::new();
    for w in words {
        *map.entry(w.to_string()).or_insert(0) += 1;
    }
    println!("{:?}", map);
    map
}
