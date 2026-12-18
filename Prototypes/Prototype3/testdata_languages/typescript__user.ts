export interface User {
    id: number;
    name: string;
}

export function label(user: User): string {
    const prefix: string = "user";
    return `${prefix}-${user.id}`;
}
