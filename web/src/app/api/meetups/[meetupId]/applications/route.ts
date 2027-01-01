import { changeOfMeetup, readOfMeetup } from "@/server/meetup-api";

export const GET = readOfMeetup("/applications", ["status"]);
export const POST = changeOfMeetup("POST", "/applications", ({ message }) => ({ message }));
