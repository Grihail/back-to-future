package com.futureold.entity;

import java.util.List;

import net.minecraft.entity.Entity;

/** A vehicle with more than one passenger: extra riders sit on hidden seats. */
public interface SeatVehicle {

    /** Puts a seat of its in its place (both sides; the client learns of its seats here). */
    void placeSeat(EntityBoatSeat seat);

    /** Puts the rider of a seat in its place. */
    void placeSeatRider(EntityBoatSeat seat, Entity rider);

    /** A loaded seat that found it again (server). */
    void adoptSeat(EntityBoatSeat seat);

    /** Whether the seat is still one of its own (server; else the seat leaves). */
    boolean hasSeat(EntityBoatSeat seat);

    /** A passenger gets off where it lets it. */
    void dismount(Entity rider);

    /** The mounted y offset a seat's rider sits at. */
    double seatMountedYOffset(EntityBoatSeat seat);

    /** getPassengers: the first, then those on its seats (server). */
    List<Entity> passengers();

    /** startRiding: the entity gets on where there is room (server). */
    void addPassenger(Entity rider);
}
