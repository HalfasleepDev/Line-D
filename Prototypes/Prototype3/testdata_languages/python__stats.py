import math


class Stats:
    def __init__(self, values):
        self.values = values

    def mean(self) -> float:
        return sum(self.values) / len(self.values)


if __name__ == "__main__":
    print(Stats([1, 2, 3]).mean())
