import { changeOfMeetup, readOfMeetup } from "@/server/meetup-api";

export const GET = readOfMeetup("/applications");
export const POST = changeOfMeetup("POST", "/applications", ({ message }) => ({ message }));
